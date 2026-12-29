package dev.wafiul.kasa.domain.policy

import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.engine.support.testTx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransactionValidatorTest {

    @Test
    fun `valid confirmed expense passes`() {
        assertTrue(TransactionValidator.isValid(testTx(type = TransactionType.EXPENSE, direction = Direction.OUT)))
    }

    @Test
    fun `confirmed without accountId is rejected A5`() {
        val errors = TransactionValidator.validate(
            testTx(status = TransactionStatus.CONFIRMED, accountId = null)
        )
        assertTrue(TransactionValidator.ACCOUNT_REQUIRED_FOR_CONFIRMED in errors)
    }

    @Test
    fun `pending without accountId is allowed`() {
        assertTrue(
            TransactionValidator.isValid(
                testTx(status = TransactionStatus.PENDING, accountId = null)
            )
        )
    }

    @Test
    fun `ignored without accountId is allowed`() {
        assertTrue(
            TransactionValidator.isValid(
                testTx(status = TransactionStatus.IGNORED, accountId = null)
            )
        )
    }

    @Test
    fun `confirmed transfer requires distinct target account`() {
        val missingTarget = TransactionValidator.validate(
            testTx(type = TransactionType.TRANSFER, direction = Direction.OUT, accountId = 1L, targetAccountId = null)
        )
        assertTrue(TransactionValidator.TRANSFER_TARGET_REQUIRED in missingTarget)

        val sameTarget = TransactionValidator.validate(
            testTx(type = TransactionType.TRANSFER, direction = Direction.OUT, accountId = 1L, targetAccountId = 1L)
        )
        assertTrue(TransactionValidator.TRANSFER_TARGET_MUST_DIFFER in sameTarget)
    }

    @Test
    fun `valid confirmed transfer with fee passes and non transfer target or fee fails`() {
        assertTrue(
            TransactionValidator.isValid(
                testTx(type = TransactionType.TRANSFER, direction = Direction.OUT, accountId = 1L, targetAccountId = 2L, fee = 2_500L)
            )
        )
        assertTrue(
            TransactionValidator.TARGET_ONLY_FOR_TRANSFER in TransactionValidator.validate(
                testTx(type = TransactionType.EXPENSE, accountId = 1L, targetAccountId = 2L)
            )
        )
        assertTrue(
            TransactionValidator.FEE_ONLY_ON_TRANSFER in TransactionValidator.validate(
                testTx(type = TransactionType.EXPENSE, direction = Direction.OUT, accountId = 1L, fee = 2_500L)
            )
        )
    }

    @Test
    fun `type and direction matrix is enforced for confirmed`() {
        assertFalse(TransactionValidator.isValid(testTx(type = TransactionType.EXPENSE, direction = Direction.IN)))
        assertFalse(TransactionValidator.isValid(testTx(type = TransactionType.INCOME, direction = Direction.OUT)))
        assertFalse(
            TransactionValidator.isValid(
                testTx(type = TransactionType.TRANSFER, direction = Direction.IN, accountId = 1L, targetAccountId = 2L)
            )
        )
        assertTrue(TransactionValidator.isValid(testTx(type = TransactionType.INCOME, direction = Direction.IN)))
    }

    @Test
    fun `debt new is IN and debt settlement is OUT`() {
        assertTrue(
            TransactionValidator.isValid(
                testTx(type = TransactionType.DEBT, direction = Direction.IN, linkedId = null)
            )
        )
        assertTrue(
            TransactionValidator.isValid(
                testTx(id = 2L, type = TransactionType.DEBT, direction = Direction.OUT, linkedId = 1L)
            )
        )
        assertFalse(
            TransactionValidator.isValid(
                testTx(id = 3L, type = TransactionType.DEBT, direction = Direction.OUT, linkedId = null)
            )
        )
    }

    @Test
    fun `receivable new is OUT and receivable settlement is IN`() {
        assertTrue(
            TransactionValidator.isValid(
                testTx(type = TransactionType.RECEIVABLE, direction = Direction.OUT, linkedId = null)
            )
        )
        assertTrue(
            TransactionValidator.isValid(
                testTx(id = 2L, type = TransactionType.RECEIVABLE, direction = Direction.IN, linkedId = 1L)
            )
        )
    }

    @Test
    fun `settlement requires linked type status and self link guard`() {
        assertTrue(
            TransactionValidator.LINKED_ONLY_FOR_DEBT_OR_RECEIVABLE in TransactionValidator.validate(
                testTx(id = 2L, type = TransactionType.EXPENSE, linkedId = 1L)
            )
        )
        assertTrue(
            TransactionValidator.SETTLEMENT_MUST_BE_CONFIRMED in TransactionValidator.validate(
                testTx(id = 2L, type = TransactionType.DEBT, direction = Direction.OUT, status = TransactionStatus.PENDING, linkedId = 1L)
            )
        )
        assertTrue(
            TransactionValidator.SELF_LINK_NOT_ALLOWED in TransactionValidator.validate(
                testTx(id = 5L, type = TransactionType.DEBT, direction = Direction.OUT, linkedId = 5L)
            )
        )
    }

    @Test
    fun `amount and fee universal invariants apply on all statuses`() {
        assertTrue(
            TransactionValidator.AMOUNT_MUST_BE_POSITIVE in TransactionValidator.validate(
                testTx(amount = 0L, status = TransactionStatus.PENDING)
            )
        )
        assertTrue(
            TransactionValidator.FEE_MUST_BE_NON_NEGATIVE in TransactionValidator.validate(
                testTx(fee = -1L, status = TransactionStatus.IGNORED)
            )
        )
    }

    @Test
    fun `split parent cannot also be child and split child cannot be settlement`() {
        assertTrue(
            TransactionValidator.SPLIT_CHILD_CANNOT_BE_SPLIT_PARENT in TransactionValidator.validate(
                testTx(isSplitParent = true, parentId = 9L)
            )
        )
        assertTrue(
            TransactionValidator.SPLIT_CHILD_CANNOT_BE_SETTLEMENT in TransactionValidator.validate(
                testTx(id = 3L, type = TransactionType.DEBT, direction = Direction.OUT, parentId = 9L, linkedId = 1L)
            )
        )
    }

    @Test
    fun `requireValid throws with reason list`() {
        try {
            TransactionValidator.requireValid(testTx(accountId = null))
            throw AssertionError("Expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains(TransactionValidator.ACCOUNT_REQUIRED_FOR_CONFIRMED))
        }
        assertEquals(0, TransactionValidator.validate(testTx()).size)
    }
}
