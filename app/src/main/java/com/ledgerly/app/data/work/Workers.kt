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
import com.ledgerly.app.data.billing.ProCache
import com.ledgerly.app.data.export.AutoBackupKey
import com.ledgerly.app.data.repository.LedgerRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
 * Daily backup to the folder the user picked once (Storage Access Framework), a Ledgerly Pro
 * feature. Writes ledgerly_auto_YYYY-MM-DD.json and keeps the newest [KEEP] of its own files;
 * never touches anything else in the folder. If the user set a backup passphrase the file is an
 * encrypted envelope (see [com.ledgerly.app.data.export.BackupCrypto]); otherwise plain JSON.
 */
class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = (applicationContext as LedgerlyApp).container.repository
        return when (runBackup(applicationContext, repo)) {
            Outcome.SAVED, Outcome.SKIPPED -> Result.success()
            Outcome.WRITE_FAILED -> Result.retry()
            Outcome.KEY_UNAVAILABLE -> Result.failure()
        }
    }

    enum class Outcome { SAVED, SKIPPED, WRITE_FAILED, KEY_UNAVAILABLE }

    companion object {
        const val PREFIX = "ledgerly_auto_"
        const val KEEP = 7

        /**
         * SKIPPED when no folder is set or Pro isn't unlocked. With encryption on, a key problem
         * returns KEY_UNAVAILABLE and nothing is written: it never silently falls back to plain JSON.
         */
        suspend fun runBackup(context: Context, repo: LedgerRepository): Outcome = withContext(Dispatchers.IO) {
            val uriString = repo.settingNow(LedgerRepository.KEY_BACKUP_URI)?.takeIf { it.isNotBlank() }
                ?: return@withContext Outcome.SKIPPED
            if (!ProCache.isPro(context)) return@withContext Outcome.SKIPPED
            val plain = repo.exportAll()
            val payload = try {
                AutoBackupKey(context).encryptOrNull(plain) ?: plain
            } catch (e: Exception) {
                return@withContext Outcome.KEY_UNAVAILABLE
            }
            val folder = DocumentFile.fromTreeUri(context, Uri.parse(uriString)) ?: return@withContext Outcome.WRITE_FAILED
            if (!folder.canWrite()) return@withContext Outcome.WRITE_FAILED
            val name = "$PREFIX${LocalDate.now()}.json"
            folder.findFile(name)?.delete()
            val file = folder.createFile("application/json", name) ?: return@withContext Outcome.WRITE_FAILED
            val ok = runCatching {
                context.contentResolver.openOutputStream(file.uri)?.use { it.write(payload.toByteArray(Charsets.UTF_8)) } != null
            }.getOrDefault(false)
            if (!ok) return@withContext Outcome.WRITE_FAILED
            folder.listFiles()
                .filter { it.name?.startsWith(PREFIX) == true }
                .sortedByDescending { it.name }
                .drop(KEEP)
                .forEach { it.delete() }
            repo.putSetting(LedgerRepository.KEY_LAST_BACKUP, System.currentTimeMillis().toString())
            Outcome.SAVED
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
