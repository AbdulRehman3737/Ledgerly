package com.ledgerly.app.update

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability

/**
 * Google Play in-app updates. Ledgerly has no server of its own, so Play is the only way to hear
 * about a new version:
 *
 * - At most once a day (on start) it asks Play whether an update exists.
 * - Priority 4–5 updates use the IMMEDIATE (full-screen) flow; everything else is FLEXIBLE: it
 *   downloads in the background and [updateReady] turns true so the UI can offer "Restart".
 * - Installs that didn't come from Play (debug builds, sideloads, emulators without Play) skip
 *   all of it. Every Play call is guarded: a failure only means no update prompt, never a crash
 *   or a slower start.
 *
 * Create it in `onCreate` (it registers an activity-result launcher), then call [onResume]
 * from `onResume` and [onDestroy] from `onDestroy`.
 */
class AppUpdater(private val activity: ComponentActivity) {

    private val prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _updateReady = mutableStateOf(false)
    /** True once a flexible update has downloaded and only needs a restart to install. */
    val updateReady: State<Boolean> get() = _updateReady

    private val launcher: ActivityResultLauncher<IntentSenderRequest> =
        activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            // Cancelled or failed: nothing to do; tomorrow's check will offer it again.
            if (result.resultCode != android.app.Activity.RESULT_OK) prefs.edit().putBoolean(KEY_FLOW_STARTED, false).apply()
        }

    private val manager: AppUpdateManager? = if (isFromPlay(activity)) {
        try {
            AppUpdateManagerFactory.create(activity.applicationContext)
        } catch (t: Throwable) {
            Log.w(TAG, "In-app updates unavailable", t)
            null
        }
    } else null

    private val listener = InstallStateUpdatedListener { state ->
        when (state.installStatus()) {
            InstallStatus.DOWNLOADED -> _updateReady.value = true
            InstallStatus.FAILED, InstallStatus.CANCELED -> prefs.edit().putBoolean(KEY_FLOW_STARTED, false).apply()
            else -> Unit
        }
    }
    private var listening = false

    /** Call from onResume: resumes an interrupted update, and runs the daily check when due. */
    fun onResume() {
        val m = manager ?: return
        val now = System.currentTimeMillis()
        val due = now - prefs.getLong(KEY_LAST_CHECK, 0L) >= CHECK_INTERVAL_MS
        val inFlight = prefs.getBoolean(KEY_FLOW_STARTED, false)
        if (!due && !inFlight) return
        if (due) prefs.edit().putLong(KEY_LAST_CHECK, now).apply()
        guarded {
            m.appUpdateInfo
                .addOnSuccessListener { info -> guarded { handle(m, info, startNew = due) } }
                .addOnFailureListener { e -> Log.i(TAG, "Update check failed: ${e.message}") }
        }
    }

    /** Installs a downloaded flexible update; the app restarts. */
    fun completeUpdate() {
        val m = manager ?: return
        _updateReady.value = false
        prefs.edit().putBoolean(KEY_FLOW_STARTED, false).apply()
        guarded { m.completeUpdate().addOnFailureListener { e -> Log.i(TAG, "Complete update failed: ${e.message}") } }
    }

    fun onDestroy() {
        val m = manager ?: return
        if (listening) guarded { m.unregisterListener(listener) }
        listening = false
    }

    private fun handle(m: AppUpdateManager, info: AppUpdateInfo, startNew: Boolean) {
        // A flexible update finished downloading while Ledgerly was closed.
        if (info.installStatus() == InstallStatus.DOWNLOADED) {
            _updateReady.value = true
            return
        }
        // An immediate update was interrupted (app backgrounded): Play expects us to resume it.
        if (info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS) {
            if (info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) start(m, info, AppUpdateType.IMMEDIATE)
            else listen(m)
            return
        }
        if (!startNew) {
            if (info.installStatus() == InstallStatus.DOWNLOADING || info.installStatus() == InstallStatus.PENDING) listen(m)
            else prefs.edit().putBoolean(KEY_FLOW_STARTED, false).apply()
            return
        }
        if (info.updateAvailability() != UpdateAvailability.UPDATE_AVAILABLE) return
        val type = chooseFlow(
            priority = info.updatePriority(),
            immediateAllowed = info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE),
            flexibleAllowed = info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE),
        ) ?: return
        if (type == AppUpdateType.FLEXIBLE) listen(m)
        start(m, info, type)
    }

    private fun start(m: AppUpdateManager, info: AppUpdateInfo, type: Int) {
        prefs.edit().putBoolean(KEY_FLOW_STARTED, true).apply()
        m.startUpdateFlowForResult(info, launcher, AppUpdateOptions.newBuilder(type).build())
    }

    private fun listen(m: AppUpdateManager) {
        if (listening) return
        m.registerListener(listener)
        listening = true
    }

    private inline fun guarded(block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            Log.w(TAG, "In-app update step failed", t)
        }
    }

    companion object {
        private const val TAG = "AppUpdater"
        private const val PREFS = "app_update"
        private const val KEY_LAST_CHECK = "last_check_at"
        private const val KEY_FLOW_STARTED = "flow_started"
        private const val CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000
        private const val PLAY_STORE = "com.android.vending"

        /** Priority 4–5 means "must have now" (full screen); anything else downloads in the background. */
        fun chooseFlow(priority: Int, immediateAllowed: Boolean, flexibleAllowed: Boolean): Int? = when {
            priority >= 4 && immediateAllowed -> AppUpdateType.IMMEDIATE
            flexibleAllowed -> AppUpdateType.FLEXIBLE
            else -> null
        }

        /** In-app updates only work for installs Play knows about; anything else would just error. */
        private fun isFromPlay(context: Context): Boolean = try {
            val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getInstallerPackageName(context.packageName)
            }
            installer == PLAY_STORE
        } catch (t: Throwable) {
            false
        }
    }
}
