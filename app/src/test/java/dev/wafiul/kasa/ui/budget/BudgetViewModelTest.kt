package dev.wafiul.kasa.ui.budget

import dev.wafiul.kasa.data.repository.FakeCategoryRepository
import dev.wafiul.kasa.data.repository.FakeTransactionRepository
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.engine.support.testCategory
import dev.wafiul.kasa.engine.support.testTx
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BudgetViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val clock: Clock = Clock.fixed(Instant.parse("2027-01-15T00:00:00Z"), ZoneOffset.UTC)
    private val yearMonth = "2027-01"

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun setBudget_stores_and_retrieves_budget() = runTest {
        val repo = FakeBudgetRepository()
        val viewModel = BudgetViewModel(repo, FakeCategoryRepository(), FakeTransactionRepository(), clock)

        viewModel.setYearMonth(yearMonth)
        viewModel.setBudget(1L, 500_000L)

        assertTrue(repo.budgets.value.containsKey(Pair(1L, yearMonth)))
        assertEquals(500_000L, repo.budgets.value[Pair(1L, yearMonth)]!!.amountLimit)
        assertNull(viewModel.error.value)
    }

    @Test
    fun setBudget_rejects_negative_amount() = runTest {
        val repo = FakeBudgetRepository()
        val viewModel = BudgetViewModel(repo, FakeCategoryRepository(), FakeTransactionRepository(), clock)

        viewModel.setYearMonth(yearMonth)
        viewModel.setBudget(1L, -100L)

        assertFalse(repo.budgets.value.containsKey(Pair(1L, yearMonth)))
        assertEquals("Nominal anggaran tidak boleh negatif", viewModel.error.value)
    }

    @Test
    fun deleteBudget_removes_budget() = runTest {
        val repo = FakeBudgetRepository().apply {
            budgets.value = budgets.value + (
                Pair(1L, yearMonth) to dev.wafiul.kasa.data.local.entity.BudgetEntity(
                    categoryId = 1L,
                    yearMonth = yearMonth,
                    amountLimit = 500_000L,
                    createdAt = clock.millis(),
                    updatedAt = clock.millis()
                )
            )
        }
        val viewModel = BudgetViewModel(repo, FakeCategoryRepository(), FakeTransactionRepository(), clock)

        viewModel.setYearMonth(yearMonth)
        viewModel.deleteBudget(1L)

        assertFalse(repo.budgets.value.containsKey(Pair(1L, yearMonth)))
        assertNull(viewModel.error.value)
    }
}
