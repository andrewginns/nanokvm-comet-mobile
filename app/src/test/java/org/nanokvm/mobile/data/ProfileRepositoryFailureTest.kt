package org.nanokvm.mobile.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nanokvm.mobile.runtime.DesktopBinding
import org.nanokvm.mobile.runtime.DesktopLauncher
import org.nanokvm.mobile.runtime.DesktopSettings
import org.nanokvm.mobile.runtime.PinchSlot
import org.nanokvm.mobile.runtime.KeySequence
import org.nanokvm.mobile.runtime.MinimalModeShortcuts

class ProfileRepositoryFailureTest {
    @Test fun desktopOverridesBelongToOneTrustedDestinationAndAreRemovedOnReplacement() = runTest {
        val store = FakePreferencesDataStore()
        val repository = ProfileRepository(store)
        val desk = HostProfile.Default.copy(id = "desk")
        val other = desk.copy(id = "other")
        val custom = DesktopSettings(DesktopLauncher.CommandPalette, gestures = false)
            .assign(PinchSlot.BottomLeft, DesktopBinding.App("Notepad"))
        suspend fun stored() = (ProfileRepository(store).profiles.first() as ProfileCatalogState.Ready).desktopSettings
        repository.upsert(desk)
        repository.upsert(other)
        repository.setDesktopSettings(desk, custom)
        repository.upsert(desk.copy(name = "Renamed"))
        repository.setDesktopSettings(desk.copy(host = "192.0.2.99"), DesktopSettings())
        assertEquals(mapOf(desk.microphonePromptKey() to custom), stored())
        repository.upsert(desk.copy(trustedCertificateSha256 = "AB".repeat(32)))
        repository.upsert(desk)
        assertTrue(stored().isEmpty())
        repository.setDesktopSettings(desk, custom)
        repository.setDesktopSettings(desk, DesktopSettings())
        assertTrue(stored().isEmpty())
        repository.setDesktopSettings(desk, custom)
        repository.delete(desk.id)
        repository.upsert(desk)
        assertTrue(stored().isEmpty())
        repository.setDesktopSettings(other, custom)
        repository.reset()
        repository.upsert(other)
        assertTrue(stored().isEmpty())
    }

    @Test fun shortcutsFollowOnlyTheApprovedDestinationAndForgetEditedOrRemovedTargets() = runTest {
        val store = FakePreferencesDataStore()
        val repository = ProfileRepository(store)
        val desk = HostProfile.Default.copy(id = "desk")
        val other = desk.copy(id = "other")
        val custom = MinimalModeShortcuts(KeySequence.parse("Ctrl+1, F6")!!, KeySequence.Empty)
        suspend fun stored() = (ProfileRepository(store).profiles.first() as ProfileCatalogState.Ready)
            .minimalModeShortcuts

        repository.upsert(desk)
        repository.upsert(other)
        assertTrue(stored().isEmpty())
        repository.setMinimalModeShortcuts(desk, custom)
        repository.setMinimalModeShortcuts(other, MinimalModeShortcuts.Disabled)
        repository.upsert(desk.copy(name = "Studio"))
        assertEquals(mapOf(
            desk.microphonePromptKey() to custom,
            other.microphonePromptKey() to MinimalModeShortcuts.Disabled,
        ), stored())
        repository.setMinimalModeShortcuts(other, MinimalModeShortcuts.Default)
        repository.setMinimalModeShortcuts(desk.copy(host = "192.0.2.100"), MinimalModeShortcuts.Disabled)
        assertEquals(mapOf(desk.microphonePromptKey() to custom), stored())

        val once = desk.copy(trustedCertificateSha256 = List(32) { "CD" }.joinToString(":"))
        repository.setMinimalModeShortcuts(once, custom)
        assertEquals(mapOf(once.microphonePromptKey() to custom), stored())
        repository.upsert(desk.copy(username = "changed"))
        repository.upsert(desk)
        assertTrue(stored().isEmpty())
        repository.setMinimalModeShortcuts(desk, custom)
        repository.delete(desk.id)
        repository.setMinimalModeShortcuts(desk, custom)
        repository.upsert(desk)
        assertTrue(stored().isEmpty())
        repository.setMinimalModeShortcuts(desk, MinimalModeShortcuts.Disabled)
        repository.reset()
        repository.upsert(desk)
        assertTrue(stored().isEmpty())
    }

    @Test
    fun `mic confirmation is remembered only for the selected profile and can be restored`() = runTest {
        val store = FakePreferencesDataStore()
        val repository = ProfileRepository(store)
        val desk = HostProfile.Default.copy(id = "desk")
        val other = desk.copy(id = "second")
        repository.upsert(desk)
        repository.upsert(other)
        suspend fun skipped() = (ProfileRepository(store).profiles.first() as ProfileCatalogState.Ready)
            .skippedMicrophonePrompts
        assertTrue(skipped().isEmpty())
        repository.setSkipMicrophoneConfirmation(desk, true)
        assertEquals(setOf(desk.microphonePromptKey()), skipped())
        assertFalse(other.microphonePromptKey() in skipped())
        repository.upsert(desk.copy(name = "Office"))
        assertEquals(setOf(desk.microphonePromptKey()), skipped())
        repository.setSkipMicrophoneConfirmation(other, true)
        repository.setSkipMicrophoneConfirmation(desk, false)
        assertEquals(setOf(other.microphonePromptKey()), skipped())
        repository.delete(other.id)
        repository.setSkipMicrophoneConfirmation(other, true)
        repository.upsert(other)
        assertTrue(skipped().isEmpty())
        repository.setSkipMicrophoneConfirmation(other, true)
        repository.reset()
        repository.upsert(other)
        assertTrue(skipped().isEmpty())
    }

    @Test
    fun `replacing a host port login or pin restores the microphone prompt even when changed back`() = runTest {
        val desk = HostProfile.Default.copy(id = "desk")
        val pin = List(32) { "AB" }.joinToString(":")
        for (changed in listOf(
            desk.copy(host = "192.0.2.7"), desk.copy(port = 8443),
            desk.copy(username = "other"), desk.copy(trustedCertificateSha256 = pin),
        )) {
            val repo = ProfileRepository(FakePreferencesDataStore())
            repo.upsert(desk)
            repo.setSkipMicrophoneConfirmation(desk, true)
            assertNotEquals(desk.microphonePromptKey(), changed.microphonePromptKey())
            repo.upsert(changed)
            assertEquals(ProfileCatalogState.Ready(listOf(changed)), repo.profiles.first())
            repo.setSkipMicrophoneConfirmation(desk, true)
            assertEquals(ProfileCatalogState.Ready(listOf(changed)), repo.profiles.first())
            repo.upsert(desk)
            assertEquals(ProfileCatalogState.Ready(listOf(desk)), repo.profiles.first())
        }
    }

    @Test
    fun `a connection approved once cannot change profile trust or skip another certificate's prompt`() = runTest {
        val repo = ProfileRepository(FakePreferencesDataStore())
        val desk = HostProfile.Default.copy(id = "desk")
        repo.upsert(desk)
        val once = desk.copy(trustedCertificateSha256 = List(32) { "CD" }.joinToString(":"))
        repo.setSkipMicrophoneConfirmation(once, true)
        val catalog = repo.profiles.first() as ProfileCatalogState.Ready
        assertEquals(desk, catalog.profiles.single())
        assertEquals(setOf(once.microphonePromptKey()), catalog.skippedMicrophonePrompts)
        assertFalse(desk.microphonePromptKey() in catalog.skippedMicrophonePrompts)
        assertFalse(once.copy(trustedCertificateSha256 = "EF".repeat(32)).microphonePromptKey() in catalog.skippedMicrophonePrompts)
        repo.setSkipMicrophoneConfirmation(once.copy(host = "192.0.2.101"), true)
        assertEquals(catalog, repo.profiles.first())
    }

    @Test
    fun `connecting once after a certificate change keeps the saved pin and prompts for the old leaf`() = runTest {
        val repo = ProfileRepository(FakePreferencesDataStore())
        val saved = HostProfile.Default.copy(trustedCertificateSha256 = List(32) { "AB" }.joinToString(":"))
        val temporary = saved.copy(trustedCertificateSha256 = List(32) { "CD" }.joinToString(":"))
        repo.upsert(saved)
        repo.setSkipMicrophoneConfirmation(temporary, true)
        repo.setSkipMicrophoneConfirmation(saved, false)
        val catalog = repo.profiles.first() as ProfileCatalogState.Ready
        assertEquals(listOf(saved), catalog.profiles)
        assertEquals(setOf(temporary.microphonePromptKey()), catalog.skippedMicrophonePrompts)
        assertFalse(saved.microphonePromptKey() in catalog.skippedMicrophonePrompts)
        repo.setSkipMicrophoneConfirmation(temporary, false)
        assertEquals(ProfileCatalogState.Ready(listOf(saved)), repo.profiles.first())
    }

    @Test
    fun `remembered connection follows its saved ID and is cleared on delete or reset`() = runTest {
        val store = FakePreferencesDataStore()
        val repository = ProfileRepository(store)
        val rack = HostProfile.Default.copy(id = "rack")
        val desk = HostProfile.Default.copy(id = "desk")
        repository.upsert(rack)
        repository.upsert(desk)
        repository.recordConnectedProfile(desk.id)
        repository.setReconnectOnLaunch(true)
        val renamed = desk.copy(name = "Renamed desk")
        repository.upsert(renamed)
        repository.delete(rack.id)
        val reloaded = ProfileRepository(store)
        assertEquals(
            ProfileCatalogState.Ready(
                listOf(renamed), reconnectOnLaunch = true, lastConnectedProfileId = desk.id,
            ),
            reloaded.profiles.first(),
        )

        reloaded.delete(desk.id)
        reloaded.recordConnectedProfile(desk.id)
        assertEquals(
            ProfileCatalogState.Ready(emptyList(), reconnectOnLaunch = true), reloaded.profiles.first(),
        )
        reloaded.upsert(rack)
        reloaded.recordConnectedProfile(rack.id)
        reloaded.reset()
        reloaded.upsert(rack)
        assertEquals(
            ProfileCatalogState.Ready(listOf(rack), reconnectOnLaunch = true), reloaded.profiles.first(),
        )
    }

    @Test
    fun `a transient read failure is unavailable without replacing data and a retry recovers`() =
        runTest {
            var collections = 0
            val store = FakePreferencesDataStore(
                dataFactory = {
                    flow {
                        collections++
                        if (collections == 1) throw IOException("temporary read failure")
                        emit(emptyPreferences())
                    }
                },
            )
            val repository = ProfileRepository(store)

            val unavailable = repository.profiles.first()
            val recovered = repository.profiles.first()

            assertEquals(ProfileCatalogState.Unavailable, unavailable)
            assertEquals(ProfileCatalogState.Ready(emptyList()), recovered)
            assertEquals(2, collections)
        }

    @Test
    fun `a failed atomic write is reported and a later retry starts from authoritative data`() =
        runTest {
            val failure = IOException("temporary write failure")
            val store = FakePreferencesDataStore(writeFailures = ArrayDeque(listOf(failure)))
            val repository = ProfileRepository(store)
            val profile = HostProfile(
                id = "desk",
                name = "Desk",
                host = "192.0.2.20",
                port = 443,
                useHttps = true,
                username = "admin",
            )

            val observed = runCatching { repository.upsert(profile) }.exceptionOrNull()

            assertEquals(IOException::class.java, observed?.javaClass)
            assertEquals(failure.message, observed?.message)
            assertEquals(ProfileCatalogState.Ready(emptyList()), repository.profiles.first())

            repository.upsert(profile)

            assertEquals(ProfileCatalogState.Ready(listOf(profile)), repository.profiles.first())
        }
}

private class FakePreferencesDataStore(
    private val dataFactory: (() -> Flow<Preferences>)? = null,
    private val writeFailures: ArrayDeque<Throwable> = ArrayDeque(),
) : DataStore<Preferences> {
    private var current: Preferences = emptyPreferences()

    override val data: Flow<Preferences>
        get() = dataFactory?.invoke() ?: flow { emit(current) }

    override suspend fun updateData(
        transform: suspend (t: Preferences) -> Preferences,
    ): Preferences {
        writeFailures.removeFirstOrNull()?.let { throw it }
        return transform(current).also { current = it }
    }
}
