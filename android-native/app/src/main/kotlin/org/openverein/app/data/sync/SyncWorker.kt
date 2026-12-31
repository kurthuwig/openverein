package org.openverein.app.data.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import org.openverein.app.OpenVereinApp

/**
 * WorkManager background worker that flushes pending offline edits and refreshes members
 * as soon as Android reports network connectivity (even after app restart).
 */
class SyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? OpenVereinApp ?: return Result.failure()
        return when (app.syncManager.syncNow()) {
            SyncOutcome.SUCCESS, SyncOutcome.SKIPPED_NO_SESSION, SyncOutcome.AUTH_EXPIRED -> Result.success()
            SyncOutcome.RETRY -> Result.retry()
        }
    }
}
