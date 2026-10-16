package com.ledgerly.app.data.work

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ledgerly.app.LedgerlyApp
import com.ledgerly.app.data.repository.LedgerRepository
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Posts recurring transactions that came due (also runs at app start). */
class RecurringWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = (applicationContext as LedgerlyApp).container.repository
        repo.postDueRecurring()
        return Result.success()
    }
}

/**
 * Daily backup to the folder the user picked once (Storage Access Framework). Writes
 * ledgerly_auto_YYYY-MM-DD.json and keeps the newest [KEEP] of its own files; never touches
 * anything else in the folder.
 */
class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = (applicationContext as LedgerlyApp).container.repository
        return if (runBackup(applicationContext, repo)) Result.success() else Result.retry()
    }

    companion object {
        const val PREFIX = "ledgerly_auto_"
        const val KEEP = 7

        /** Returns false only when a folder is configured but writing failed. */
        suspend fun runBackup(context: Context, repo: LedgerRepository): Boolean {
            val uriString = repo.settingNow(LedgerRepository.KEY_BACKUP_URI)?.takeIf { it.isNotBlank() } ?: return true
            val folder = DocumentFile.fromTreeUri(context, Uri.parse(uriString)) ?: return false
            if (!folder.canWrite()) return false
            val name = "$PREFIX${LocalDate.now()}.json"
            folder.findFile(name)?.delete()
            val file = folder.createFile("application/json", name) ?: return false
            val ok = runCatching {
                context.contentResolver.openOutputStream(file.uri)?.use { it.write(repo.exportAll().toByteArray(Charsets.UTF_8)) } != null
            }.getOrDefault(false)
            if (!ok) return false
            folder.listFiles()
                .filter { it.name?.startsWith(PREFIX) == true }
                .sortedByDescending { it.name }
                .drop(KEEP)
                .forEach { it.delete() }
            repo.putSetting(LedgerRepository.KEY_LAST_BACKUP, System.currentTimeMillis().toString())
            return true
        }
    }
}

object Workers {
    fun schedule(context: Context) {
        val wm = WorkManager.getInstance(context)
        wm.enqueueUniquePeriodicWork(
            "recurring",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<RecurringWorker>(12, TimeUnit.HOURS).build(),
        )
        wm.enqueueUniquePeriodicWork(
            "budget-alerts",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<BudgetAlertWorker>(6, TimeUnit.HOURS).build(),
        )
        wm.enqueueUniquePeriodicWork(
            "auto-backup",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<AutoBackupWorker>(1, TimeUnit.DAYS).build(),
        )
    }
}
