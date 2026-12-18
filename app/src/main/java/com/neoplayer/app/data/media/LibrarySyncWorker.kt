package com.neoplayer.app.data.media

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.neoplayer.app.NeoPlayerApplication
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

/** Uses the application-owned scanner and mutex; no second database or reader is constructed. */
class LibrarySyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    internal fun resultForStatus(status: String): Result =
        if (status == "INCOMPLETE") Result.retry() else Result.success()

    override suspend fun doWork(): Result {
        return try {
            val scanner = (applicationContext as NeoPlayerApplication).container.scanner
            val summary = scanner.scanDeviceMediaStore(force = true)
            resultForStatus(summary.status)
        } catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { Result.retry() }
    }
}

object LibrarySyncScheduler {
    const val IMMEDIATE = "neo-library-reconciliation"
    const val PERIODIC = "neo-library-periodic-reconciliation"

    fun install(context: Context) {
        // Startup can precede a WorkManager test initializer in host-side tests.
        manager(context)?.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<LibrarySyncWorker>(15, TimeUnit.MINUTES).build())
        enqueue(context)
    }

    fun enqueue(context: Context) {
        manager(context)?.enqueueUniqueWork(IMMEDIATE, ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<LibrarySyncWorker>().build())
    }

    private fun manager(context: Context): WorkManager? = try { WorkManager.getInstance(context) }
        catch (_: IllegalStateException) { null }
}
