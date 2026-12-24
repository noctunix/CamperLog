package app.restvolt.camperlog.widget

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChecklistWidgetFeedbackTest {

    private val zone = ZoneId.of("UTC")
    private val failedAt = Instant.parse("2026-10-05T10:00:00Z")
    private val store = ChecklistWidgetFeedbackStore(
        ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("checklist-feedback-test", Context.MODE_PRIVATE),
    )

    @Test
    fun withoutAFailureNothingIsShown() {
        assertEquals(false, store.hasActiveFailure(failedAt, zone))
    }

    @Test
    fun aFailureIsShownForTheWindowOfTheLogbookFeedback() {
        store.markFailed(failedAt)

        assertEquals(true, store.hasActiveFailure(failedAt.plusSeconds(60), zone))
        assertEquals(false, store.hasActiveFailure(failedAt.plus(LOG_ROW_FEEDBACK_WINDOW), zone))
    }

    @Test
    fun aFailureEndsWithTheDay() {
        store.markFailed(Instant.parse("2026-10-05T23:58:00Z"))

        assertEquals(false, store.hasActiveFailure(Instant.parse("2026-10-06T00:01:00Z"), zone))
    }

    @Test
    fun clearingRemovesTheFailure() {
        store.markFailed(failedAt)

        store.clear()

        assertEquals(false, store.hasActiveFailure(failedAt, zone))
    }
}
