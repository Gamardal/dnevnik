package ru.dnevnikplus.app.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import ru.dnevnikplus.app.data.DiaryCache
import ru.dnevnikplus.app.data.DnevnikRuRepository
import ru.dnevnikplus.app.data.SessionStorage
import ru.dnevnikplus.app.notifyNewGradesAndroid
import ru.dnevnikplus.app.syncWidgetAndroid
import java.util.concurrent.TimeUnit

class GradeSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val session = SessionStorage.load(applicationContext) ?: return Result.success()
        if (session.isDemo) return Result.success()

        val result = DnevnikRuRepository.fetchLive(session)
        val currentSession = SessionStorage.load(applicationContext)
        if (currentSession == null || currentSession.isDemo || currentSession.accessToken != session.accessToken) {
            return Result.success()
        }
        if (result.snapshot.grades.isNotEmpty() || result.snapshot.schedule.isNotEmpty()) {
            val mergedHw = DiaryCache.applyCompletedHomework(applicationContext, result.snapshot.homework)
            val finalSnapshot = result.snapshot.copy(homework = mergedHw)
            DiaryCache.save(applicationContext, finalSnapshot)
            notifyNewGradesAndroid(applicationContext, finalSnapshot.grades)
            syncWidgetAndroid(applicationContext, finalSnapshot)
            TomorrowScheduleNotification.showIfDue(applicationContext, finalSnapshot.schedule)
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "dnevnik_grade_sync"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<GradeSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
