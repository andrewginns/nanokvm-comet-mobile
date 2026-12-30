package org.nanokvm.mobile

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.nanokvm.mobile.data.HostProfile
import org.nanokvm.mobile.data.ProfileCatalogState
import org.nanokvm.mobile.data.ProfileRepository
import org.nanokvm.mobile.ui.AppScreen
import org.nanokvm.mobile.ui.AppViewModel
import org.nanokvm.mobile.ui.LocalNetworkPermissionUiState

@RunWith(AndroidJUnit4::class)
class LauncherReconnectInstrumentedTest {
    @Test
    fun launcherAttemptsRememberedConnectionAndShareKeepsDestinationChoice() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = ProfileRepository(context)
        val original = repository.profiles.first() as ProfileCatalogState.Ready
        val target = HostProfile(name = "Launcher test", host = "127.0.0.1", port = 1)
        val component = ComponentName(context, MainActivity::class.java)
        try {
            repository.upsert(target)
            repository.recordConnectedProfile(target.id)
            repository.setReconnectOnLaunch(true)

            withLaunchedActivity(context, Intent.makeMainActivity(component)) { viewModel ->
                val attempt = viewModel.state.first {
                    it.localNetworkPermission != null || it.screen is AppScreen.ConnectionIssue
                }
                // A restricted device asks for LAN access. With access, the closed loopback port fails.
                val rationale = attempt.localNetworkPermission as? LocalNetworkPermissionUiState.Rationale
                val issue = attempt.screen as? AppScreen.ConnectionIssue
                assertEquals(target, rationale?.profile ?: issue?.profile)
            }

            val share = Intent(Intent.ACTION_SEND).setComponent(component).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, "shared text")
            withLaunchedActivity(context, share) { viewModel ->
                val picker = viewModel.state.first {
                    it.profileCatalogResolved && it.pendingSharedPaste != null
                }
                assertEquals(AppScreen.Profiles, picker.screen)
                assertNull(picker.localNetworkPermission)
            }
        } finally {
            repository.delete(target.id)
            original.lastConnectedProfileId?.let { repository.recordConnectedProfile(it) }
            repository.setReconnectOnLaunch(original.reconnectOnLaunch)
        }
    }

    private suspend fun withLaunchedActivity(
        context: Context,
        intent: Intent,
        verify: suspend (AppViewModel) -> Unit,
    ) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        // Observe the Activity by class because it scrubs the share intent during onCreate.
        val monitor = instrumentation.addMonitor(MainActivity::class.java.name, null, false)
        var activity: MainActivity? = null
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            val launched = instrumentation.waitForMonitorWithTimeout(monitor, 10_000L) as? MainActivity
                ?: error("MainActivity did not launch")
            activity = launched
            lateinit var viewModel: AppViewModel
            instrumentation.runOnMainSync { viewModel = ViewModelProvider(launched)[AppViewModel::class.java] }
            withTimeout(10_000L) { verify(viewModel) }
        } finally {
            instrumentation.removeMonitor(monitor)
            activity?.let { instrumentation.runOnMainSync { it.finishAndRemoveTask() } }
            instrumentation.waitForIdleSync()
        }
    }
}
