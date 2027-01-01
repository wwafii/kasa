package dev.wafiul.kasa.domain.policy

import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.engine.support.testTx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitAndSettlementTest {

    private val parent = testTx(id = 10L, amount = 100_000L, isSplitParent = true)
    private val c1 = testTx(id = 11L, amount = 60_000L, parentId = 10L)
    private val c2 = testTx(id = 12L, amount = 40_000L, parentId = 10L)

    @Test
    fun `valid exact split passes`() {
        assertTrue(SplitValidator.isValid(parent, listOf(c1, c2)))
    }

    @Test
    fun `split sum must equal parent exactly`() {
        assertTrue(
            SplitValidator.SUM_MISMATCH in SplitValidator.validate(
                parent,
                listOf(c1, c2.copy(amount = 39_999L))
            )
        )
    }

    @Test
    fun `split rejects unflagged parent empty children nested or wrong parent`() {
        assertTrue(SplitValidator.PARENT_FLAG_REQUIRED in SplitValidator.validate(parent.copy(isSplitParent = false), listOf(c1, c2)))
        assertTrue(SplitValidator.CHILDREN_EMPTY in SplitValidator.validate(parent, emptyList()))
        assertTrue(
            SplitValidator.PARENT_CANNOT_BE_CHILD in SplitValidator.validate(
                parent.copy(parentTransactionId = 99L),
                listOf(c1, c2)
            )
        )
        assertTrue(
            SplitValidator.CHILD_WRONG_PARENT in SplitValidator.validate(
                parent,
                listOf(c1, c2.copy(parentTransactionId = 99L))
            )
        )
        assertTrue(
            SplitValidator.CHILD_CANNOT_BE_PARENT in SplitValidator.validate(
                parent,
                listOf(c1, c2.copy(isSplitParent = true))
            )
        )
    }

    @Test
    fun `split rejects non positive children and self reference`() {
        assertTrue(SplitValidator.CHILD_AMOUNT_MUST_BE_POSITIVE in SplitValidator.validate(parent, listOf(c1, c2.copy(amount = 0L))))
        assertTrue(SplitValidator.CHILD_CANNOT_SELF_REFERENCE in SplitValidator.validate(parent, listOf(c1, c1.copy(id = 10L))))
    }

    @Test
    fun `split child sum overflow is rejected without wrapping`() {
        val bigParent = parent.copy(amount = Long.MAX_VALUE)
        val children = listOf(
            c1.copy(amount = Long.MAX_VALUE - 1L),
            c2.copy(amount = Long.MAX_VALUE - 1L)
        )
        assertTrue(SplitValidator.SUM_MISMATCH in SplitValidator.validate(bigParent, children))
    }

    @Test
    fun `expected settlement direction`() {
        assertEquals(Direction.OUT, SettlementCalculator.expectedDirection(TransactionType.DEBT))
        assertEquals(Direction.IN, SettlementCalculator.expectedDirection(TransactionType.RECEIVABLE))
        try {
            SettlementCalculator.expectedDirection(TransactionType.EXPENSE)
            throw AssertionError("Expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("EXPENSE"))
        }
    }

    @Test
    fun `open target eligibility rules`() {
        val debt = testTx(id = 1L, type = TransactionType.DEBT, direction = Direction.IN, amount = 100_000L)
        assertTrue(SettlementCalculator.isOpenTarget(debt))
        assertFalse(SettlementCalculator.isOpenTarget(null))
        assertFalse(SettlementCalculator.isOpenTarget(debt.copy(isSettled = true)))
        assertFalse(SettlementCalculator.isOpenTarget(debt.copy(status = TransactionStatus.PENDING)))
        assertFalse(SettlementCalculator.isOpenTarget(debt.copy(isSplitParent = true)))
        assertFalse(SettlementCalculator.isOpenTarget(debt.copy(parentTransactionId = 50L)))
        assertFalse(SettlementCalculator.isOpenTarget(debt.copy(linkedTransactionId = 99L)))
        assertFalse(SettlementCalculator.isOpenTarget(debt.copy(type = TransactionType.EXPENSE, direction = Direction.OUT)))
        assertFalse(SettlementCalculator.isOpenTarget(debt.copy(id = 0L)))
    }

    @Test
    fun `canApplyPayment enforces direction type status and cap boundary`() {
        val debt = testTx(id = 1L, type = TransactionType.DEBT, direction = Direction.IN, amount = 100_000L)
        assertTrue(
            SettlementCalculator.canApplyPayment(debt, 0L, 100_000L, TransactionType.DEBT, Direction.OUT, TransactionStatus.CONFIRMED)
        )
        assertTrue(
            SettlementCalculator.canApplyPayment(debt, 30_000L, 70_000L, TransactionType.DEBT, Direction.OUT, TransactionStatus.CONFIRMED)
        )
        assertFalse(
            SettlementCalculator.canApplyPayment(debt, 30_000L, 70_001L, TransactionType.DEBT, Direction.OUT, TransactionStatus.CONFIRMED)
        )
        assertFalse(
            SettlementCalculator.canApplyPayment(debt, 0L, 10_000L, TransactionType.DEBT, Direction.IN, TransactionStatus.CONFIRMED)
        )
        assertFalse(
            SettlementCalculator.canApplyPayment(debt, 0L, 10_000L, TransactionType.RECEIVABLE, Direction.OUT, TransactionStatus.CONFIRMED)
        )
        assertFalse(
            SettlementCalculator.canApplyPayment(debt, 0L, 10_000L, TransactionType.DEBT, Direction.OUT, TransactionStatus.PENDING)
        )
        assertFalse(
            SettlementCalculator.canApplyPayment(debt, 0L, 0L, TransactionType.DEBT, Direction.OUT, TransactionStatus.CONFIRMED)
        )
        assertFalse(
            SettlementCalculator.canApplyPayment(debt, 100_000L, 1L, TransactionType.DEBT, Direction.OUT, TransactionStatus.CONFIRMED)
        )
    }

    @Test
    fun `isFullySettled boundary`() {
        assertFalse(SettlementCalculator.isFullySettled(100_000L, 99_999L))
        assertTrue(SettlementCalculator.isFullySettled(100_000L, 100_000L))
        assertTrue(SettlementCalculator.isFullySettled(100_000L, 100_001L))
    }
}
