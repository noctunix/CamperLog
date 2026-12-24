package app.restvolt.camperlog.ui.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.restvolt.camperlog.domain.ChecklistTemplate
import app.restvolt.camperlog.ui.FakeChecklistTemplateRepository
import app.restvolt.camperlog.ui.checklists.ChecklistShortcutSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChecklistShortcutViewModelTest {

    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun template(id: Long, name: String) = ChecklistTemplate(id = id, name = name, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH)

    @Test
    fun selectingATemplateFixesItAndSelectingNullRestoresLastUsedMode() = runTest(dispatcher) {
        val settings = ChecklistShortcutSettings(context)
        val viewModel = ChecklistShortcutViewModel(FakeChecklistTemplateRepository(listOf(template(1, "Abfahrt"), template(2, "Ankunft"))), settings)
        backgroundScope.launch { viewModel.uiState.collect {} }

        assertNull(viewModel.uiState.value.fixedTemplateId)

        viewModel.select(2)
        assertEquals(2L, viewModel.uiState.value.fixedTemplateId)
        assertEquals(2L, settings.values.value.fixedTemplateId)

        viewModel.select(null)
        assertNull(viewModel.uiState.value.fixedTemplateId)
    }

    @Test
    fun aDeletedFixedTemplateShowsAsLastUsedMode() = runTest(dispatcher) {
        val settings = ChecklistShortcutSettings(context)
        settings.setFixedTemplate(7)
        val templates = FakeChecklistTemplateRepository(listOf(template(1, "Abfahrt"), template(7, "Einwintern")))
        val viewModel = ChecklistShortcutViewModel(templates, settings)
        backgroundScope.launch { viewModel.uiState.collect {} }
        assertEquals(7L, viewModel.uiState.value.fixedTemplateId)

        templates.delete(7)

        assertNull(viewModel.uiState.value.fixedTemplateId)
        assertEquals(listOf("Abfahrt"), viewModel.uiState.value.templates.map { it.name })
    }
}
