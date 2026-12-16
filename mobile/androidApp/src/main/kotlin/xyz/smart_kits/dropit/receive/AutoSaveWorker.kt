package xyz.smart_kits.dropit.receive

import android.content.Context
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import xyz.smart_kits.dropit.R
import xyz.smart_kits.dropit.app
import xyz.smart_kits.dropit.shared.autoSaveable
import java.util.concurrent.TimeUnit

/**
 * Saves what came in without a tap, on Wi-Fi only (a setting, on unless turned off). The system runs it once a network that is not
 * counted is there, so a file that came while out is saved at home. Bigger files, and everything on a counted network, wait for a tap.
 * The same save as a tap ([Downloader.save]): one file at a time, and it stops where today's downloads are used up.
 */
class AutoSaveWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext.app
        val tried = mutableSetOf<Long>()
        var offline = false
        while (app.store.autoSave && app.downloader.limitUntil() == null) {      // today's downloads used up: not asked again until they start over
            // Asked again each time round: more may have come in, and a tap may have saved one meanwhile
            val (letter, file) = autoSaveable(app.letters.all.value, app.store.autoSaveSince, System.currentTimeMillis())
                .firstOrNull { (_, f) -> f.seq !in tried && app.store.autoSaveTries(f.seq!!) < MAX_FAILS } ?: break
            tried += file.seq ?: break
            when (val result = app.downloader.save(letter, file)) {
                // Its notice, when it is still there, opens the file from now on. One that was swiped away does not come back
                is Downloader.Result.Saved -> if (letter.files.size == 1 && app.arrivals.showing(letter.id)) {
                    app.arrivals.downloadResult(letter.id, applicationContext.getString(R.string.dl_saved, file.name), result.uri, file.mime)
                }
                // Each try may count as a download: after a few, the file waits for a tap
                Downloader.Result.Offline -> { app.store.autoSaveFailed(file.seq!!); offline = true; break }
                is Downloader.Result.LimitToday, Downloader.Result.Unsupported -> break
                else -> app.store.autoSaveFailed(file.seq!!)
            }
        }
        return if (offline && runAttemptCount < TRIES) Result.retry() else Result.success()
    }

    companion object {
        private const val TRIES = 4
        private const val MAX_FAILS = 3

        fun enqueue(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || !context.app.store.autoSave) return   // saving needs Android 10
            val request = OneTimeWorkRequestBuilder<AutoSaveWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            // One after the one that is running, never beside it
            WorkManager.getInstance(context).enqueueUniqueWork("auto-save", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }

        fun cancel(context: Context) { WorkManager.getInstance(context).cancelUniqueWork("auto-save") }
    }
}
