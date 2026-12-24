package app.restvolt.camperlog.widget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.restvolt.camperlog.CamperLogApp
import kotlinx.coroutines.CancellationException
import java.time.Duration

private const val WORK_NAME = "widget_refresh"

/** Puffer, damit der Lauf sicher nach Ablauf der Rückmeldungen liegt. */
private val REFRESH_SLACK: Duration = Duration.ofSeconds(5)

/**
 * Plant ein einmaliges Neuzeichnen aller Widgets nach [delay], etwa wenn ein Rückgängig-Knopf
 * abläuft; ein bereits geplanter Lauf wird ersetzt.
 *
 * @param context beliebiger Context der App
 * @param delay Wartezeit bis zum Neuzeichnen
 */
fun scheduleWidgetRefresh(context: Context, delay: Duration) {
    val request = OneTimeWorkRequestBuilder<WidgetRefreshWorker>().setInitialDelay(delay.plus(REFRESH_SLACK)).build()
    WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
}

/** Zeichnet die platzierten Widgets einmal neu; Fehler landen im Diagnoseprotokoll. */
class WidgetRefreshWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        try {
            updateWidgets(applicationContext)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            (applicationContext as CamperLogApp).diagnosticsLog.appendWidgetFailure(error)
        }
        return Result.success()
    }
}
