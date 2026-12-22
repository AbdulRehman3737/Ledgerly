package com.ledgerly.app

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.ledgerly.app.data.billing.BillingRepository
import com.ledgerly.app.data.billing.PlayBillingRepository
import com.ledgerly.app.data.db.LedgerDatabase
import com.ledgerly.app.data.db.MIGRATION_1_2
import com.ledgerly.app.data.db.MIGRATION_2_3
import com.ledgerly.app.data.db.MIGRATION_3_4
import com.ledgerly.app.data.repository.LedgerRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database: LedgerDatabase by lazy {
        Room.databaseBuilder(appContext, LedgerDatabase::class.java, LedgerDatabase.NAME)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
            .build()
    }
    val repository: LedgerRepository by lazy { LedgerRepository(database) }

    private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Ledgerly Pro entitlement. Widgets re-render whenever it changes so the Pro prompt appears or goes. */
    val billing: BillingRepository by lazy {
        PlayBillingRepository(appContext) { widgetScope.launch { com.ledgerly.app.widget.LedgerWidgets.refresh(appContext) } }
    }
}

class LedgerlyApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        com.ledgerly.app.data.work.Notifier.createChannels(this)
        com.ledgerly.app.data.work.Workers.schedule(this)
    }
}
