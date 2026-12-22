package com.ledgerly.app

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ledgerly.app.domain.model.ThemeMode
import com.ledgerly.app.ui.LedgerViewModel
import com.ledgerly.app.ui.approot.LedgerlyAppRoot
import com.ledgerly.app.ui.screens.lock.LockScreen
import com.ledgerly.app.ui.theme.LedgerlyTheme

/** FragmentActivity (still a ComponentActivity) so BiometricPrompt can attach for app lock. */
class MainActivity : FragmentActivity() {

    /** True until the user authenticates; re-armed after 30s in the background. */
    private val locked = mutableStateOf(true)
    private var stoppedAt = 0L
    /** Bumped whenever the app is opened from "Add" (shortcut, widget, reminder). */
    private val addRequests = mutableStateOf(0)
    /** Bumped when a widget (placed without Pro) asks to open the Ledgerly Pro page. */
    private val proRequests = mutableStateOf(0)
    /** Play in-app updates; a no-op outside Play installs. */
    private var updater: com.ledgerly.app.update.AppUpdater? = null

    private fun handleIntent(intent: android.content.Intent?) {
        if (intent?.action == com.ledgerly.app.data.work.Notifier.ACTION_ADD) addRequests.value++
        if (intent?.action == ACTION_OPEN_PRO) proRequests.value++
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
        handleIntent(intent)
        updater = runCatching { com.ledgerly.app.update.AppUpdater(this) }.getOrNull()
        setContent {
            val vm: LedgerViewModel = viewModel()
            LaunchedEffect(addRequests.value) { if (addRequests.value > 0) vm.pendingAdd.value = true }
            LaunchedEffect(proRequests.value) { if (proRequests.value > 0) vm.pendingPro.value = true }
            val theme by vm.themeMode.collectAsStateWithLifecycle()
            val appLock by vm.appLock.collectAsStateWithLifecycle()
            val secure by vm.secureScreen.collectAsStateWithLifecycle()
            val isLocked by locked
            val dark = when (theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            DisposableEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            LaunchedEffect(secure) {
                if (secure) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            LedgerlyTheme(darkTheme = dark) {
                if (appLock && isLocked) {
                    LockScreen(onUnlock = { authenticate() })
                    LaunchedEffect(Unit) { authenticate() }
                } else {
                    LedgerlyAppRoot(
                        vm = vm,
                        darkTheme = dark,
                        updateReady = updater?.updateReady?.value == true,
                        onRestartForUpdate = { updater?.completeUpdate() },
                    )
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        stoppedAt = SystemClock.elapsedRealtime()
    }

    override fun onResume() {
        super.onResume()
        // Restore/refresh Ledgerly Pro from Play on every start and resume (catches refunds,
        // pending purchases that completed, and purchases made on another device).
        (application as LedgerlyApp).container.billing.refresh()
        // Daily Play update check (and resuming one already under way). Never blocks or throws.
        updater?.onResume()
    }

    override fun onDestroy() {
        updater?.onDestroy()
        super.onDestroy()
    }

    override fun onStart() {
        super.onStart()
        if (stoppedAt != 0L && SystemClock.elapsedRealtime() - stoppedAt > 30_000) locked.value = true
    }

    companion object {
        const val ACTION_OPEN_PRO = "com.ledgerly.app.OPEN_PRO"
    }

    private fun authenticate() {
        val allowed = BIOMETRIC_WEAK or DEVICE_CREDENTIAL
        if (BiometricManager.from(this).canAuthenticate(allowed) != BiometricManager.BIOMETRIC_SUCCESS) {
            // No screen lock on the device: nothing to verify against, so don't trap the user.
            locked.value = false
            return
        }
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    locked.value = false
                }
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(getString(R.string.main_unlock_title))
                .setSubtitle(getString(R.string.main_unlock_subtitle))
                .setAllowedAuthenticators(allowed)
                .build(),
        )
    }
}
