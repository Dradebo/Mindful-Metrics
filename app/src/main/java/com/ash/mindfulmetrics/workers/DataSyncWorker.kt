package com.ash.mindfulmetrics.workers

import android.content.Context
import androidx.room.Room
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.ash.mindfulmetrics.data.AppDatabase
import com.ash.mindfulmetrics.data.repository.DashboardRepository

class DataSyncWorker(
    context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val db = Room.databaseBuilder(
                applicationContext,
                AppDatabase::class.java,
                "mindful-metrics-db"
            ).fallbackToDestructiveMigration().build()

            val repository = DashboardRepository(applicationContext, db)
            repository.refreshAllData()

            Result.success()
        } catch (exception: Exception) {
            Result.retry()
        }
    }
}