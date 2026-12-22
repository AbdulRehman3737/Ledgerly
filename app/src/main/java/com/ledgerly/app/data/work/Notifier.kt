package com.ledgerly.app.data.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ledgerly.app.LedgerlyApp
import com.ledgerly.app.MainActivity
import com.ledgerly.app.R
import com.ledgerly.app.data.repository.LedgerRepository
import com.ledgerly.app.domain.money.Currencies
import com.ledgerly.app.domain.money.MoneyFormatter
import com.ledgerly.app.domain.stats.Statistics
import com.ledgerly.app.domain.time.Period
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.util.concurrent.TimeUnit

/** Local notifications only — nothing leaves the phone. */
object Notifier {
    const val CHANNEL_REMINDERS = "reminders"
    const val CHANNEL_BUDGETS = "budgets"
    const val ACTION_ADD = "com.ledgerly.app.ADD"
    const val KEY_REMINDER_TIME = "reminder_time"   // "HH:mm", empty = off
    const val KEY_BUDGET_ALERTS = "budget_alerts"   // "1" = on

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL_REMINDERS, context.getString(R.string.notif_channel_reminders), NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CHANNEL_BUDGETS, context.getString(R.string.notif_channel_budgets), NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun canPost(context: Context) =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun openApp(context: Context, add: Boolean): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (add) action = ACTION_ADD
        }
        return PendingIntent.getActivity(context, if (add) 1 else 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    @Suppress("MissingPermission")
    fun post(context: Context, channel: String, id: Int, title: String, body: String, add: Boolean) {
        if (!canPost(context)) return
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(openApp(context, add))
            .build()
        NotificationManagerCompat.from(context).notify(id, n)
    }

    /** (Re)schedules the daily reminder at "HH:mm", or cancels it when [time] is blank. */
    fun scheduleReminder(context: Context, time: String?) {
        val wm = WorkManager.getInstance(context)
        val t = time?.takeIf { it.isNotBlank() }?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        if (t == null) {
            wm.cancelUniqueWork("reminder")
            return
        }
        val now = LocalDateTime.now()
        var next = now.toLocalDate().atTime(t)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val delay = Duration.between(now, next).toMinutes()
        wm.enqueueUniquePeriodicWork(
            "reminder",
            ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,
            PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS).setInitialDelay(delay, TimeUnit.MINUTES).build(),
        )
    }

    /**
     * Budget alerts at 80% and 100% of a monthly budget, each sent once per budget per month
     * (remembered in settings so repeated checks never spam).
     */
    suspend fun checkBudgets(context: Context, repo: LedgerRepository) {
        if (repo.settingNow(KEY_BUDGET_ALERTS) != "1") return
        val ledger = repo.ledger.first() ?: return
        val month = YearMonth.now()
        val period = Period(month.atDay(1), month.atEndOfMonth())
        val txs = repo.transactions.first()
        val categories = repo.categoriesAll.first().associateBy { it.id }
        val currency = Currencies.resolve(ledger.currencyCode)
        for (b in repo.budgets.first()) {
            if (b.amountMinor <= 0) continue
            val spent = if (b.categoryId == null) Statistics.expense(txs, period) else Statistics.spentForCategory(txs, b.categoryId, period)
            val pct = spent * 100 / b.amountMinor
            val level = when {
                pct >= 100 -> 100
                pct >= 80 -> 80
                else -> continue
            }
            val key = "alerted_${b.id}_${month}_$level"
            if (repo.settingNow(key) == "1") continue
            repo.putSetting(key, "1")
            val name = b.categoryId?.let { categories[it]?.name } ?: context.getString(R.string.common_overall)
            val left = b.amountMinor - spent
            val body = if (level == 100) context.getString(R.string.notif_budget_over_body, MoneyFormatter.format(-left, currency))
            else context.getString(R.string.notif_budget_left_body, MoneyFormatter.format(left, currency), month.month.name.lowercase().replaceFirstChar { it.uppercase() })
            val title = context.getString(if (level == 100) R.string.notif_budget_used_up_title else R.string.notif_budget_80_title, name)
            post(context, CHANNEL_BUDGETS, (b.id * 10 + level / 100).toInt(), title, body, add = false)
        }
    }
}

/** Daily nudge — only if nothing has been logged today. */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = (applicationContext as LedgerlyApp).container.repository
        if (repo.ledger.first() == null) return Result.success()
        val today = LocalDate.now().toEpochDay()
        val loggedToday = repo.transactions.first().any { it.transaction.dateEpochDay == today }
        if (!loggedToday) {
            Notifier.post(applicationContext, Notifier.CHANNEL_REMINDERS, 1, applicationContext.getString(R.string.notif_reminder_title), applicationContext.getString(R.string.notif_reminder_body), add = true)
        }
        return Result.success()
    }
}

class BudgetAlertWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        Notifier.checkBudgets(applicationContext, (applicationContext as LedgerlyApp).container.repository)
        return Result.success()
    }
}
