package app.restvolt.camperlog.widget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.restvolt.camperlog.CamperLogApp
import kotlinx.coroutines.CancellationException
import java.time.ZonedDateTime

private const val WORK_NAME = "widget_midnight"

/**
 * Plant das ungenaue Neuzeichnen der Widgets kurz nach Mitternacht, damit tagesabhängige Angaben (Reisetag,
 * „zuletzt vor n Tagen") auch ohne Datenänderung weiterzählen: ein einmaliger Job, der sich nach jedem Lauf selbst neu einplant.
 */
class WidgetMidnightScheduler(private val context: Context) {

    /** Plant den nächsten Lauf neu, ein bereits geplanter wird ersetzt. */
    fun schedule() = enqueue(ExistingWorkPolicy.REPLACE)

    /** Plant den nächsten Lauf nur, wenn noch keiner geplant ist; sicher bei jedem Prozessstart. */
    fun ensureScheduled() = enqueue(ExistingWorkPolicy.KEEP)

    /** Verwirft den geplanten Lauf. */
    fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    private fun enqueue(policy: ExistingWorkPolicy) {
        val request = OneTimeWorkRequestBuilder<WidgetMidnightWorker>()
            .setInitialDelay(delayUntilNextMidnight(ZonedDateTime.now()))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, policy, request)
    }
}

/** Zeichnet die Widgets nach Mitternacht neu und plant den Lauf für den nächsten Tag, solange es Widgets gibt. */
class WidgetMidnightWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (!hasWidgets(applicationContext)) return Result.success()
        try {
            updateWidgets(applicationContext)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            (applicationContext as CamperLogApp).diagnosticsLog.appendWidgetFailure(error)
        } finally {
            WidgetMidnightScheduler(applicationContext).schedule()
        }
        return Result.success()
    }
}
