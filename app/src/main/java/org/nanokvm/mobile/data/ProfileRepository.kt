package org.nanokvm.mobile.data

import org.nanokvm.mobile.DeviceTarget
import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import java.security.MessageDigest
import java.util.Base64
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val profileStorageCorruptedKey = booleanPreferencesKey("profile_storage_corrupted")
private const val MIC_PROMPT_PREFIX = "skip_microphone_confirmation_"
private fun micPromptPreference(profileId: String) = stringPreferencesKey(MIC_PROMPT_PREFIX + profileId)

/**
 * A local UI preference, never an Android permission or certificate pin. Include the actual
 * certificate for a "Connect once" session without copying that pin into trusted profiles.
 */
internal fun HostProfile.microphonePromptKey(): String {
    val destination = listOf(id, baseUrl, username, trustedCertificateSha256.orEmpty()).joinToString("\u0000")
    return Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(destination.encodeToByteArray()))
}

internal val profilePreferencesCorruptionHandler: ReplaceFileCorruptionHandler<Preferences> =
    ReplaceFileCorruptionHandler {
        mutablePreferencesOf(profileStorageCorruptedKey to true)
    }

private val Context.profileDataStore by preferencesDataStore(
    name = "nanokvm_profiles",
    corruptionHandler = profilePreferencesCorruptionHandler,
)

sealed interface ProfileCatalogState {
    data class Ready(
        val profiles: List<HostProfile>,
        val reconnectOnLaunch: Boolean = false,
        val lastConnectedProfileId: String? = null,
        val skippedMicrophonePrompts: Set<String> = emptySet(),
    ) : ProfileCatalogState
    data object Corrupted : ProfileCatalogState
    data object Unavailable : ProfileCatalogState
}

interface ProfilesRepository {
    val profiles: Flow<ProfileCatalogState>
    suspend fun upsert(profile: HostProfile)
    suspend fun delete(profileId: String)
    suspend fun reset()
    suspend fun setReconnectOnLaunch(enabled: Boolean)
    suspend fun recordConnectedProfile(profileId: String)
    suspend fun setSkipMicrophoneConfirmation(profile: HostProfile, skip: Boolean)
}

class ProfileRepository internal constructor(
    private val dataStore: DataStore<Preferences>,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ProfilesRepository {
    constructor(
        context: Context,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    ) : this(context.profileDataStore, ioDispatcher)

    private val profilesKey = stringPreferencesKey("profiles_v1")
    private val reconnectOnLaunchKey = booleanPreferencesKey("reconnect_on_launch")
    private val lastConnectedProfileKey = stringPreferencesKey("last_connected_profile_id")

    override val profiles: Flow<ProfileCatalogState> = dataStore.data
        .map { preferences ->
            if (preferences[profileStorageCorruptedKey] == true) {
                return@map corruptedProfileCatalogState()
            }
            val profiles = preferences[profilesKey]?.let { encoded ->
                ProfileCodec.decode(encoded).getOrElse { return@map corruptedProfileCatalogState() }
            }.orEmpty()
            ProfileCatalogState.Ready(
                profiles = profiles,
                reconnectOnLaunch = preferences[reconnectOnLaunchKey] ?: false,
                lastConnectedProfileId = preferences[lastConnectedProfileKey],
                skippedMicrophonePrompts = profiles.mapNotNullTo(mutableSetOf()) {
                    preferences[micPromptPreference(it.id)]
                },
            )
        }
        .catch { error ->
            when (error) {
                is CorruptionException -> emit(corruptedProfileCatalogState())
                is IOException -> emit(ProfileCatalogState.Unavailable)
                else -> throw error
            }
        }
        .flowOn(ioDispatcher)

    override suspend fun upsert(profile: HostProfile) = withContext(ioDispatcher) {
        ProfileInputPolicy.requireValid(profile)
        dataStore.edit { preferences ->
            val current = decodeForWrite(preferences).toMutableList()
            val index = current.indexOfFirst { it.id == profile.id }
            val prompt = micPromptPreference(profile.id)
            if (preferences[prompt] != null &&
                current.getOrNull(index)?.microphonePromptKey() != profile.microphonePromptKey()
            ) {
                preferences.remove(prompt)
            }
            if (index >= 0) current[index] = profile else current += profile
            preferences[profilesKey] = ProfileCodec.encode(current)
        }
        Unit
    }

    override suspend fun delete(profileId: String) = withContext(ioDispatcher) {
        dataStore.edit { preferences ->
            val remaining = decodeForWrite(preferences).filterNot { it.id == profileId }
            preferences[profilesKey] = ProfileCodec.encode(remaining)
            preferences.remove(micPromptPreference(profileId))
            if (preferences[lastConnectedProfileKey] == profileId) {
                preferences.remove(lastConnectedProfileKey)
            }
        }
        Unit
    }

    override suspend fun reset() = withContext(ioDispatcher) {
        dataStore.edit { preferences ->
            preferences.remove(profileStorageCorruptedKey)
            preferences.remove(lastConnectedProfileKey)
            preferences.asMap().keys.filter { it.name.startsWith(MIC_PROMPT_PREFIX) }
                .forEach { preferences.remove(it) }
            preferences[profilesKey] = ProfileCodec.encode(emptyList())
        }
        Unit
    }

    override suspend fun setReconnectOnLaunch(enabled: Boolean) = withContext(ioDispatcher) {
        dataStore.edit { preferences ->
            decodeForWrite(preferences)
            preferences[reconnectOnLaunchKey] = enabled
        }
        Unit
    }

    override suspend fun recordConnectedProfile(profileId: String) = withContext(ioDispatcher) {
        dataStore.edit { preferences ->
            if (decodeForWrite(preferences).any { it.id == profileId }) {
                preferences[lastConnectedProfileKey] = profileId
            }
        }
        Unit
    }

    override suspend fun setSkipMicrophoneConfirmation(profile: HostProfile, skip: Boolean) =
        withContext(ioDispatcher) {
            dataStore.edit { preferences ->
                val saved = decodeForWrite(preferences).firstOrNull { it.id == profile.id } ?: return@edit
                if (saved.baseUrl != profile.baseUrl || saved.username != profile.username) return@edit
                // A changed certificate can be approved for just this connection. Bind the
                // choice to the approved leaf without replacing the saved certificate.
                if (saved.trustedCertificateSha256 != null && profile.trustedCertificateSha256 == null) return@edit
                val key = micPromptPreference(profile.id)
                val destination = profile.microphonePromptKey()
                if (skip) preferences[key] = destination
                else if (preferences[key] == destination) preferences.remove(key)
            }
            Unit
        }

    private fun decodeForWrite(preferences: Preferences): List<HostProfile> {
        if (preferences[profileStorageCorruptedKey] == true) {
            throw ProfileStorageCorruptedException()
        }
        val encoded = preferences[profilesKey]
        if (encoded == null) return emptyList()
        return ProfileCodec.decode(encoded).getOrElse { error ->
            throw ProfileStorageCorruptedException(error)
        }
    }
}

class ProfileStorageCorruptedException(
    cause: Throwable? = null,
) : Exception("Profile storage is corrupt and requires reset", cause)

internal object ProfileCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    fun encode(profiles: List<HostProfile>): String = json.encodeToString(
        profiles.map { profile ->
            // Untouched HTTP records from an older app version remain readable until the editor
            // upgrades them. New and edited records are rejected by ProfileRepository.upsert.
            ProfileInputPolicy.requireValid(ProfileInputPolicy.prospectiveHttps(profile))
            ProfileRecord.fromDomain(profile)
        },
    )

    fun decode(encoded: String): Result<List<HostProfile>> = runCatching {
        json.decodeFromString<List<ProfileRecord>>(encoded).map(ProfileRecord::toDomain)
    }
}

@Serializable
private data class ProfileRecord(
    val id: String,
    val name: String = DeviceTarget.profileName,
    val host: String = "192.0.2.250",
    val port: Int = 443,
    @SerialName("https") val useHttps: Boolean = true,
    val username: String = "admin",
    val requiresTotp: Boolean = false,
    @SerialName("certificate") val trustedCertificateSha256: String? = null,
) {
    fun toDomain(): HostProfile {
        val profile = HostProfile(
            id = id,
            name = name,
            host = host,
            port = port,
            useHttps = useHttps,
            username = username,
            requiresTotp = requiresTotp,
            trustedCertificateSha256 = trustedCertificateSha256,
        )
        ProfileInputPolicy.requireValid(ProfileInputPolicy.prospectiveHttps(profile))
        return profile
    }

    companion object {
        fun fromDomain(profile: HostProfile): ProfileRecord = ProfileRecord(
            id = profile.id,
            name = profile.name,
            host = profile.host,
            port = profile.port,
            useHttps = profile.useHttps,
            username = profile.username,
            requiresTotp = profile.requiresTotp,
            trustedCertificateSha256 = profile.trustedCertificateSha256,
        )
    }
}

private fun corruptedProfileCatalogState() = ProfileCatalogState.Corrupted
