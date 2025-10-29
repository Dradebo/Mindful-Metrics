package com.ash.mindfulmetrics.workers

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.ash.mindfulmetrics.data.DatabaseProvider
import com.ash.mindfulmetrics.data.repository.DashboardRepository

class DataSyncWorker(
    context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val db = DatabaseProvider.getDatabase(applicationContext)
            val repository = DashboardRepository(applicationContext, db)
            repository.refreshAllData()

            Result.success()
        } catch (exception: Exception) {
            Result.retry()
        }
    }
}