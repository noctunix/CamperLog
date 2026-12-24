package app.restvolt.camperlog.ui.checklists

import app.restvolt.camperlog.domain.Checklist
import app.restvolt.camperlog.domain.ChecklistItem
import app.restvolt.camperlog.domain.ChecklistRepository
import app.restvolt.camperlog.ui.FakeChecklistRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ChecklistViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun checklist(vararg checked: Boolean) = Checklist(
        id = 1,
        vehicleId = 1,
        title = "Abfahrt",
        items = listOf("Gas zu", "Dach zu").zip(checked.toList()) { text, done -> ChecklistItem(text, done) },
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
    )

    private fun TestScope.viewModel(repository: ChecklistRepository): ChecklistViewModel =
        ChecklistViewModel(repository, 1).also {
            it.uiState.launchIn(backgroundScope)
            runCurrent()
        }

    @Test
    fun toggleItemTicksAnOpenItem() = runTest {
        val repository = FakeChecklistRepository(listOf(checklist(false, false)))

        viewModel(repository).toggleItem(0)

        assertEquals(listOf(true, false), repository.checklists.single().items.map { it.checked })
    }

    @Test
    fun toggleItemUnticksATickedItem() = runTest {
        val repository = FakeChecklistRepository(listOf(checklist(true, false)))

        viewModel(repository).toggleItem(0)

        assertEquals(listOf(false, false), repository.checklists.single().items.map { it.checked })
    }

    @Test
    fun toggleItemDoesNotOverwriteAnItemTickedElsewhereAfterTheViewLoaded() = runTest {
        val fake = FakeChecklistRepository(listOf(checklist(false, false)))
        val staleView = object : ChecklistRepository by fake {
            override fun observeChecklist(id: Long): Flow<Checklist?> = flowOf(checklist(false, false))
        }
        val viewModel = viewModel(staleView)

        fake.setItemChecked(1, position = 1, text = "Dach zu", checked = true)
        viewModel.toggleItem(0)

        assertEquals(listOf(true, true), fake.checklists.single().items.map { it.checked })
    }

    @Test
    fun toggleItemWithAnUnknownIndexDoesNothing() = runTest {
        val repository = FakeChecklistRepository(listOf(checklist(false, false)))

        viewModel(repository).toggleItem(7)

        assertEquals(listOf(false, false), repository.checklists.single().items.map { it.checked })
    }
}
