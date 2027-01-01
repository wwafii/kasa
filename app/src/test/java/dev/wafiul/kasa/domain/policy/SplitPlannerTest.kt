package dev.wafiul.kasa.domain.policy

import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.engine.support.testTx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitPlannerTest {

    private val parent = testTx(
        id = 10L,
        amount = 100_000L,
        status = TransactionStatus.CONFIRMED,
        accountId = 1L,
        counterparty = "Supermarket"
    )

    @Test
    fun build_creates_excluded_container_and_balanced_leaf_children() {
        val plan = SplitPlanner.build(
            current = parent,
            inputs = listOf(
                SplitChildInput(60_000L, categoryId = 2L, note = "Sembako"),
                SplitChildInput(40_000L, categoryId = 3L, note = "Non-pangan")
            ),
            now = 999L
        )

        assertTrue(plan.container.isSplitParent)
        assertNull(plan.container.rawNotificationText)
        assertEquals(2, plan.children.size)
        assertTrue(plan.children.all { !it.isSplitParent && it.status == TransactionStatus.CONFIRMED })
        assertTrue(plan.children.all { it.parentTransactionId == 10L })
        assertEquals(listOf(60_000L, 40_000L), plan.children.map { it.amount })
        assertTrue(SplitValidator.isValid(plan.container, plan.children))
        assertTrue(plan.children.all(TransactionValidator::isValid))
    }

    @Test
    fun transfer_fee_stays_on_first_child_so_reporting_keeps_it() {
        val transferParent = parent.copy(
            type = dev.wafiul.kasa.domain.model.TransactionType.TRANSFER,
            direction = dev.wafiul.kasa.domain.model.Direction.OUT,
            targetAccountId = 2L,
            feeAmount = 2_500L
        )
        val plan = SplitPlanner.build(
            current = transferParent,
            inputs = listOf(SplitChildInput(70_000L), SplitChildInput(30_000L)),
            now = 1L
        )
        assertEquals(2_500L, plan.children.first().feeAmount)
        assertEquals(0L, plan.children.last().feeAmount)
        assertTrue(plan.children.all(TransactionValidator::isValid))
    }

    @Test
    fun rejects_mismatched_sum_pending_container_and_single_child() {
        assertFails {
            SplitPlanner.build(parent, listOf(SplitChildInput(50_000L), SplitChildInput(49_999L)), 1L)
        }
        assertFails { SplitPlanner.build(parent, listOf(SplitChildInput(100_000L)), 1L) }
        assertFails { SplitPlanner.build(parent.copy(isSplitParent = true), listOf(SplitChildInput(50_000L), SplitChildInput(50_000L)), 1L) }
        assertFails {
            SplitPlanner.build(parent.copy(status = TransactionStatus.PENDING), listOf(SplitChildInput(50_000L), SplitChildInput(50_000L)), 1L)
        }
    }

    private fun assertFails(block: () -> Unit) {
        try {
            block()
            throw AssertionError("Expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            assertFalse(e.message.isNullOrBlank())
        }
    }
}
