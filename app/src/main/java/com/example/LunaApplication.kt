package com.example

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.example.data.local.LunaDatabase
import com.example.data.local.UserPreferencesRepository
import com.example.data.remote.GitHubReleaseChecker
import com.example.data.remote.PartnerSyncClient
import com.example.data.repository.CycleRepository
import com.example.notifications.LunaNotificationHelper
import com.example.workers.WorkScheduler

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: LunaDatabase by lazy {
        Room.databaseBuilder(appContext, LunaDatabase::class.java, "luna_cycle.db")
            .addMigrations(LunaDatabase.MIGRATION_1_2, LunaDatabase.MIGRATION_2_3)
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
    }

    val preferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(appContext)
    }

    val cycleRepository: CycleRepository by lazy {
        CycleRepository(database.cycleDao(), preferencesRepository)
    }

    val partnerSyncClient: PartnerSyncClient by lazy {
        PartnerSyncClient()
    }

    val gitHubReleaseChecker: GitHubReleaseChecker by lazy {
        GitHubReleaseChecker()
    }
}

class LunaApplication : Application(), androidx.work.Configuration.Provider {
    lateinit var container: AppContainer
        private set

    override val workManagerConfiguration: androidx.work.Configuration
        get() = androidx.work.Configuration.Builder().build()

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        LunaNotificationHelper.ensureChannels(this)
        WorkScheduler.scheduleAll(this)
    }
}
