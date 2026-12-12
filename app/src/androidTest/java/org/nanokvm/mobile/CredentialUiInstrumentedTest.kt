package org.nanokvm.mobile

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.nanokvm.mobile.data.HostProfile
import org.nanokvm.mobile.data.ThemeMode
import org.nanokvm.mobile.ui.ProfileStorageIssue
import org.nanokvm.mobile.ui.screens.ProfilesScreen
import org.nanokvm.mobile.ui.theme.NanoKvmTheme

class CredentialUiInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val profile = HostProfile(
        id = "credential-ui-profile",
        name = "Credential test KVM",
        host = "192.0.2.25",
    )

    @Test
    fun secureSavingDefaultsOffAndOrdinaryConnectUsesSessionOnlyPassword() {
        val submissions = mutableListOf<RecordedSubmission>()
        render(passwordEntryProfile = profile, submissions = submissions)

        composeRule.onNode(savePasswordToggle(ToggleableState.Off)).assertIsDisplayed()
        composeRule.onNode(hasSetTextAction()).performTextInput(ORDINARY_PASSWORD)
        composeRule.onNodeWithTag("password-connect").performClick()

        assertEquals(1, submissions.size)
        assertEquals(ORDINARY_PASSWORD, submissions.single().password)
        assertEquals(false, submissions.single().savePassword)
    }

    @Test
    fun goSubmitsThePasswordOnceAndClearsTheDialogField() {
        val submissions = mutableListOf<RecordedSubmission>()
        render(passwordEntryProfile = profile, submissions = submissions)
        val field = composeRule.onNode(hasSetTextAction())
        field.performTextInput(ORDINARY_PASSWORD)
        field.performImeAction()
        field.performImeAction()
        assertEquals(1, submissions.size)
        assertEquals(ORDINARY_PASSWORD, submissions.single().password)
        assertTrue(submissions.single().sourceBufferWasCleared)
    }

    @Test
    fun restoringSignInExplainsWhyThePasswordAndOptInWereCleared() {
        val restoration = StateRestorationTester(composeRule)
        render(passwordEntryProfile = profile, restoration = restoration)
        composeRule.onNodeWithText("Save with biometrics or device screen lock").performClick()
        composeRule.onNode(hasSetTextAction()).performTextInput(STAGED_PASSWORD)

        restoration.emulateSavedInstanceStateRestore()

        val field = composeRule.onNode(hasSetTextAction()).fetchSemanticsNode()
        assertTrue(field.config[SemanticsProperties.EditableText].text.isEmpty())
        composeRule.onNode(savePasswordToggle(ToggleableState.Off)).assertIsDisplayed()
        composeRule.onNodeWithText(
            composeRule.activity.getString(R.string.password_reenter_after_restore),
        ).assertIsDisplayed()
    }

    @Test
    fun addAndTargetedConnectionActionsRemainSeparateThroughALongList() {
        val profiles = List(20) { profile.copy(id = "desk-$it", name = "Desk $it") }
        val prepared = mutableListOf<String>()
        var added = 0
        render(profiles = profiles, onAdd = { added++ }, preparedProfileIds = prepared)

        val add = composeRule.onNodeWithContentDescription(
            composeRule.activity.getString(R.string.profiles_add_content_description),
        )
        val first = composeRule.onNodeWithContentDescription("Connect to Desk 0")
        assertTrue(add.fetchSemanticsNode().boundsInRoot.bottom <= first.fetchSemanticsNode().boundsInRoot.top)
        first.assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("profiles-list").performScrollToNode(hasTestTag("connect-profile-desk-19"))
        composeRule.onNodeWithContentDescription("Connect to Desk 19").assertIsDisplayed().performClick()
        assertEquals(listOf("desk-0", "desk-19"), prepared)
        assertEquals(0, added)
    }

    @Test
    fun checkingSecureSaveSubmitsAnOwnedMutableBufferForAuthentication() {
        val submissions = mutableListOf<RecordedSubmission>()
        render(passwordEntryProfile = profile, submissions = submissions)

        composeRule.onNodeWithText("Save with biometrics or device screen lock").performClick()
        composeRule.onNode(savePasswordToggle(ToggleableState.On)).assertIsDisplayed()
        composeRule.onNode(hasSetTextAction()).performTextInput(STAGED_PASSWORD)
        composeRule.onNodeWithText("Save & connect").performClick()

        assertEquals(1, submissions.size)
        assertEquals(STAGED_PASSWORD, submissions.single().password)
        assertEquals(true, submissions.single().savePassword)
        assertTrue(submissions.single().sourceBufferWasCleared)
    }

    @Test
    fun savedProfileRequestsTypedUnlockWithoutOpeningPasswordEntry() {
        val prepared = mutableListOf<String>()
        render(savedPassword = true, preparedProfileIds = prepared)

        composeRule.onNodeWithText("Unlock").assertIsDisplayed().performClick()

        assertEquals(listOf(profile.id), prepared)
        composeRule.onNodeWithText("Sign in to ${profile.name}").assertDoesNotExist()
    }

    @Test
    fun removingSavedPasswordRequiresAnExplicitAction() {
        val removedProfileIds = mutableListOf<String>()
        render(
            savedPassword = true,
            passwordEntryProfile = profile,
            removedProfileIds = removedProfileIds,
        )

        composeRule.onNodeWithText("Remove saved password").assertIsDisplayed()
        assertTrue(removedProfileIds.isEmpty())

        composeRule.onNodeWithText("Remove saved password").performClick()

        assertEquals(listOf(profile.id), removedProfileIds)
    }

    @Test
    fun settingsDialogChangesLaunchThemeAndDynamicColourPreferences() {
        val themeChanges = mutableListOf<ThemeMode>()
        val dynamicColorChanges = mutableListOf<Boolean>()
        val reconnectChanges = mutableListOf<Boolean>()
        render(
            themeChanges = themeChanges,
            dynamicColorChanges = dynamicColorChanges,
            reconnectChanges = reconnectChanges,
        )

        composeRule.onNodeWithContentDescription("Settings").performClick()
        composeRule.onNodeWithText("Reconnect on launch").performClick()
        composeRule.onNodeWithText("Dark").performScrollTo().performClick()
        composeRule.onNodeWithText("Use device colours").performScrollTo().performClick()

        assertEquals(listOf(true), reconnectChanges)
        assertEquals(listOf(ThemeMode.DARK), themeChanges)
        assertEquals(listOf(false), dynamicColorChanges)
    }

    @Test
    fun corruptStorageCanBeKeptWithoutResetAndRecoveryRemainsReachable() {
        var resetRequests = 0
        render(
            profileStorageIssue = ProfileStorageIssue.Corrupted,
            onResetProfileStorage = { resetRequests += 1 },
        )

        composeRule.onNodeWithText(
            "Resetting permanently removes every saved connection, certificate decision and protected password.",
            substring = true,
        ).assertIsDisplayed()
        composeRule.onNodeWithText("Keep data for now").performClick()

        assertEquals(0, resetRequests)
        composeRule.onNodeWithText("Saved connections remain locked").assertIsDisplayed()
        composeRule.onNodeWithText("Review recovery options").performClick()
        composeRule.onNodeWithText("Delete and reset all").performClick()

        assertEquals(1, resetRequests)
    }

    private fun render(
        profiles: List<HostProfile> = listOf(profile),
        onAdd: () -> Unit = {},
        savedPassword: Boolean = false,
        passwordEntryProfile: HostProfile? = null,
        submissions: MutableList<RecordedSubmission> = mutableListOf(),
        preparedProfileIds: MutableList<String> = mutableListOf(),
        removedProfileIds: MutableList<String> = mutableListOf(),
        themeChanges: MutableList<ThemeMode> = mutableListOf(),
        dynamicColorChanges: MutableList<Boolean> = mutableListOf(),
        reconnectChanges: MutableList<Boolean> = mutableListOf(),
        profileStorageIssue: ProfileStorageIssue? = null,
        onResetProfileStorage: () -> Unit = {},
        restoration: StateRestorationTester? = null,
    ) {
        val content: @Composable () -> Unit = {
            NanoKvmTheme {
                ProfilesScreen(
                    profiles = profiles,
                    profileCatalogResolved = true,
                    savedPasswordProfileIds = if (savedPassword) setOf(profile.id) else emptySet(),
                    profileStorageIssue = profileStorageIssue,
                    profileStorageBusy = false,
                    passwordEntryProfile = passwordEntryProfile,
                    canSavePassword = true,
                    reconnectOnLaunch = false,
                    onReconnectOnLaunchChange = { reconnectChanges += it },
                    themeMode = ThemeMode.SYSTEM,
                    useDynamicColor = true,
                    dynamicColorAvailable = true,
                    onAdd = onAdd,
                    onEdit = {},
                    onPrepareConnection = { preparedProfileIds += it.id },
                    onSubmitPassword = { _, password, savePassword ->
                        val text = password.concatToString()
                        password.fill('\u0000')
                        submissions += RecordedSubmission(
                            password = text,
                            savePassword = savePassword,
                            sourceBufferWasCleared = password.all { it == '\u0000' },
                        )
                    },
                    onDismissPassword = {},
                    onRemoveSavedCredential = { removedProfileIds += it },
                    onResetProfileStorage = onResetProfileStorage,
                    onRetryProfileStorage = {},
                    onThemeModeChange = { themeChanges += it },
                    onUseDynamicColorChange = { dynamicColorChanges += it },
                )
            }
        }
        if (restoration == null) composeRule.setContent(content) else restoration.setContent(content)
    }

    private fun savePasswordToggle(state: ToggleableState): SemanticsMatcher =
        SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, state)

    private data class RecordedSubmission(
        val password: String,
        val savePassword: Boolean,
        val sourceBufferWasCleared: Boolean,
    )

    private companion object {
        const val ORDINARY_PASSWORD = "ordinary-dummy-password"
        const val STAGED_PASSWORD = "staged-dummy-password"
    }
}
