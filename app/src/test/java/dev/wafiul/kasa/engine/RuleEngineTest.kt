package dev.wafiul.kasa.engine

import dev.wafiul.kasa.data.local.entity.RuleEntity
import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.engine.support.testAccount
import dev.wafiul.kasa.engine.support.testRule
import dev.wafiul.kasa.engine.support.testTx
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleEngineTest {
    private val engine = RuleEngine()

    private val ctxOut = RuleEngine.RuleContext(
        sourcePackage = "com.bca",
        direction = Direction.OUT,
        amount = 50_000L,
        feeAmount = 0L,
        counterparty = "Kopi Kita",
        accountHint = null
    )

    @Test
    fun `resolveAccount disambiguates per B3`() {
        assertNull(engine.resolveAccount(emptyList(), "1234"))
        assertEquals(1L, engine.resolveAccount(listOf(testAccount(1L)), null))
        assertNull(engine.resolveAccount(listOf(testAccount(1L, isActive = false)), null))

        val two = listOf(testAccount(1L, hint = "1111"), testAccount(2L, hint = "2222"))
        assertNull(engine.resolveAccount(two, null))
        assertEquals(2L, engine.resolveAccount(two, "****2222"))
        assertNull(engine.resolveAccount(two, "9999"))

        val duplicateHints = listOf(testAccount(1L, hint = "1111"), testAccount(2L, hint = "1111"))
        assertNull(engine.resolveAccount(duplicateHints, "1111"))
    }

    @Test
    fun `matches combines criteria and normalizes counterparty`() {
        val rule = testRule(
            id = 1L,
            matchPkg = "com.bca",
            matchDir = Direction.OUT,
            matchCp = "  kopi   KITA ",
            matchAmount = 50_000L
        )
        assertTrue(engine.matches(rule, ctxOut))
        assertFalse(engine.matches(rule, ctxOut.copy(sourcePackage = "com.gojek.gopay")))
        assertFalse(engine.matches(rule, ctxOut.copy(direction = Direction.IN)))
        assertFalse(engine.matches(rule, ctxOut.copy(amount = 50_001L)))
        assertFalse(engine.matches(rule, ctxOut.copy(counterparty = "Kafe Lain")))
        assertFalse(engine.matches(rule, ctxOut.copy(counterparty = null)))
    }

    @Test
    fun `all-null matcher rule is ignored and disabled rules skipped`() {
        assertFalse(engine.matches(testRule(id = 1L), ctxOut))
        assertFalse(engine.matches(testRule(id = 2L, matchCp = "kopi", enabled = false), ctxOut))
    }

    @Test
    fun `priority DESC then id ASC wins regardless of input order`() = runTest {
        val low = testRule(id = 1L, priority = 1, matchCp = "kopi", categoryId = 11L)
        val highLate = testRule(id = 99L, priority = 5, matchCp = "kopi", categoryId = 22L)
        val highTieFirstId = testRule(id = 10L, priority = 5, matchCp = "kopi", categoryId = 33L)
        val result = engine.classify(
            ctx = ctxOut,
            rules = listOf(low, highLate, highTieFirstId),
            resolvedAccountId = 1L,
            loadAccount = { id -> testAccount(id) },
            loadTransaction = { null },
            sumSettlements = { _, _ -> 0L }
        )
        assertEquals(TransactionStatus.CONFIRMED, result.status)
        assertEquals(33L, result.categoryId)
        assertEquals(10L, result.ruleId)
    }

    @Test
    fun `ambiguous account blocks auto CONFIRMED per D2 and uses default PENDING`() = runTest {
        val rule = testRule(id = 5L, matchCp = "kopi", type = TransactionType.EXPENSE, categoryId = 9L)
        val outResult = classifyWith(ctx = ctxOut, rules = listOf(rule), resolvedAccountId = null)
        assertEquals(TransactionStatus.PENDING, outResult.status)
        assertEquals(TransactionType.EXPENSE, outResult.type)
        assertNull(outResult.accountId)
        assertNull(outResult.categoryId)
        assertNull(outResult.ruleId)

        val inResult = classifyWith(
            ctx = ctxOut.copy(direction = Direction.IN),
            rules = listOf(testRule(id = 6L, matchDir = Direction.IN, type = TransactionType.INCOME)),
            resolvedAccountId = null
        )
        assertEquals(TransactionStatus.PENDING, inResult.status)
        assertEquals(TransactionType.INCOME, inResult.type)
    }

    @Test
    fun `no matching rule keeps resolved account on PENDING`() = runTest {
        val result = classifyWith(ctx = ctxOut, rules = emptyList(), resolvedAccountId = 7L)
        assertEquals(TransactionStatus.PENDING, result.status)
        assertEquals(7L, result.accountId)
        assertEquals(TransactionType.EXPENSE, result.type)
        assertNull(result.ruleId)
    }

    @Test
    fun `rule assignAccountId overrides resolved account and resolves ambiguity when valid`() = runTest {
        val rule = testRule(id = 5L, matchCp = "kopi", type = TransactionType.EXPENSE, accountId = 3L)
        val accounts = mapOf(3L to testAccount(3L))
        val result = engine.classify(
            ctx = ctxOut,
            rules = listOf(rule),
            resolvedAccountId = null,
            loadAccount = { accounts[it] },
            loadTransaction = { null },
            sumSettlements = { _, _ -> 0L }
        )
        assertEquals(TransactionStatus.CONFIRMED, result.status)
        assertEquals(3L, result.accountId)
    }

    @Test
    fun `rule assignAccountId inactive or missing never auto CONFIRMS`() = runTest {
        val rule = testRule(id = 5L, matchCp = "kopi", accountId = 99L)
        val onlyAccountOne = mapOf(1L to testAccount(1L))
        val result = engine.classify(
            ctx = ctxOut,
            rules = listOf(rule),
            resolvedAccountId = 1L,
            loadAccount = { onlyAccountOne[it] },
            loadTransaction = { null },
            sumSettlements = { _, _ -> 0L }
        )
        assertEquals(TransactionStatus.PENDING, result.status)
        assertEquals(1L, result.accountId)
        assertNull(result.ruleId)

        val inactiveAccounts = mapOf(99L to testAccount(99L, isActive = false))
        val inactiveResult = engine.classify(
            ctx = ctxOut,
            rules = listOf(rule),
            resolvedAccountId = 1L,
            loadAccount = { inactiveAccounts[it] ?: testAccount(it) },
            loadTransaction = { null },
            sumSettlements = { _, _ -> 0L }
        )
        assertEquals(TransactionStatus.PENDING, inactiveResult.status)
    }

    @Test
    fun `assignStatus PENDING and IGNORED are honored`() = runTest {
        val pendingRule = testRule(
            id = 8L,
            matchCp = "kopi",
            type = TransactionType.DEBT,
            categoryId = 4L,
            status = TransactionStatus.PENDING
        )
        val pending = classifyWith(ctx = ctxOut, rules = listOf(pendingRule), resolvedAccountId = 1L)
        assertEquals(TransactionStatus.PENDING, pending.status)
        assertEquals(TransactionType.DEBT, pending.type)
        assertEquals(4L, pending.categoryId)
        assertEquals(8L, pending.ruleId)
        assertNull(pending.linkedTransactionId)

        val ignoredRule = testRule(
            id = 9L,
            matchCp = "kopi",
            type = TransactionType.EXPENSE,
            status = TransactionStatus.IGNORED
        )
        val ignored = classifyWith(ctx = ctxOut, rules = listOf(ignoredRule), resolvedAccountId = 1L)
        assertEquals(TransactionStatus.IGNORED, ignored.status)
        assertEquals(9L, ignored.ruleId)
    }

    @Test
    fun `valid TRANSFER rule keeps feeAmount and requires valid target`() = runTest {
        val accounts = mapOf(1L to testAccount(1L), 2L to testAccount(2L))
        val goodRule = testRule(
            id = 1L,
            matchCp = "kopi",
            type = TransactionType.TRANSFER,
            accountId = 1L,
            targetAccountId = 2L
        )
        val good = engine.classify(
            ctx = ctxOut.copy(feeAmount = 2_500L),
            rules = listOf(goodRule),
            resolvedAccountId = 1L,
            loadAccount = { accounts[it] },
            loadTransaction = { null },
            sumSettlements = { _, _ -> 0L }
        )
        assertEquals(TransactionStatus.CONFIRMED, good.status)
        assertEquals(TransactionType.TRANSFER, good.type)
        assertEquals(2L, good.targetAccountId)
        assertEquals(2_500L, good.feeAmount)
        assertEquals(Direction.OUT, good.direction)

        val sameTarget = goodRule.copy(assignTargetAccountId = 1L)
        val invalidSame = engine.classify(
            ctx = ctxOut.copy(feeAmount = 2_500L),
            rules = listOf(sameTarget),
            resolvedAccountId = 1L,
            loadAccount = { accounts[it] },
            loadTransaction = { null },
            sumSettlements = { _, _ -> 0L }
        )
        assertEquals(TransactionStatus.PENDING, invalidSame.status)
        assertEquals(0L, invalidSame.feeAmount)

        val missingTargetRule = goodRule.copy(id = 2L, priority = 10, assignTargetAccountId = null)
        val fallbackToNext = engine.classify(
            ctx = ctxOut,
            rules = listOf(missingTargetRule, goodRule.copy(priority = 1)),
            resolvedAccountId = 1L,
            loadAccount = { accounts[it] },
            loadTransaction = { null },
            sumSettlements = { _, _ -> 0L }
        )
        assertEquals(TransactionStatus.CONFIRMED, fallbackToNext.status)
        assertEquals(TransactionType.TRANSFER, fallbackToNext.type)
    }

    @Test
    fun `non TRANSFER rule strips feeAmount and type direction mismatch does not auto confirm`() = runTest {
        val expenseRule = testRule(id = 1L, matchCp = "kopi", type = TransactionType.EXPENSE)
        val expense = classifyWith(ctx = ctxOut.copy(feeAmount = 2_000L), rules = listOf(expenseRule), resolvedAccountId = 1L)
        assertEquals(TransactionStatus.CONFIRMED, expense.status)
        assertEquals(0L, expense.feeAmount)

        val wrongDirRule = testRule(id = 2L, matchCp = "kopi", type = TransactionType.INCOME)
        val wrongDir = classifyWith(ctx = ctxOut, rules = listOf(wrongDirRule), resolvedAccountId = 1L)
        assertEquals(TransactionStatus.PENDING, wrongDir.status)
        assertEquals(TransactionType.EXPENSE, wrongDir.type)
    }

    @Test
    fun `settlement rule creates opposite direction row of same type and respects cap`() = runTest {
        val debt = testTx(id = 10L, type = TransactionType.DEBT, direction = Direction.IN, amount = 100_000L, accountId = 1L)
        val rule = testRule(id = 3L, matchCp = "budi", settlementOf = 10L)
        val txs = mapOf(10L to debt)

        suspend fun classifyDebt(amount: Long, direction: Direction, alreadyPaid: Long) = engine.classify(
            ctx = ctxOut.copy(amount = amount, direction = direction, counterparty = "Budi"),
            rules = listOf(rule),
            resolvedAccountId = 1L,
            loadAccount = { testAccount(it) },
            loadTransaction = { txs[it] },
            sumSettlements = { _, _ -> alreadyPaid }
        )

        val partial = classifyDebt(40_000L, Direction.OUT, 0L)
        assertEquals(TransactionStatus.CONFIRMED, partial.status)
        assertEquals(TransactionType.DEBT, partial.type)
        assertEquals(Direction.OUT, partial.direction)
        assertEquals(10L, partial.linkedTransactionId)
        assertEquals(0L, partial.feeAmount)

        assertEquals(TransactionStatus.CONFIRMED, classifyDebt(30_000L, Direction.OUT, 70_000L).status)
        assertEquals(TransactionStatus.PENDING, classifyDebt(30_001L, Direction.OUT, 70_000L).status)
        assertEquals(TransactionStatus.PENDING, classifyDebt(10_000L, Direction.IN, 0L).status)

        val settledDebt = testTx(id = 11L, type = TransactionType.DEBT, direction = Direction.IN, amount = 100_000L, isSettled = true)
        val settledResult = engine.classify(
            ctx = ctxOut.copy(direction = Direction.OUT, counterparty = "Budi"),
            rules = listOf(testRule(id = 4L, matchCp = "budi", settlementOf = 11L)),
            resolvedAccountId = 1L,
            loadAccount = { testAccount(it) },
            loadTransaction = { settledDebt },
            sumSettlements = { _, _ -> 100_000L }
        )
        assertEquals(TransactionStatus.PENDING, settledResult.status)
        assertNull(settledResult.linkedTransactionId)
    }

    @Test
    fun `receivable settlement IN direction links correctly`() = runTest {
        val receivable = testTx(
            id = 20L,
            type = TransactionType.RECEIVABLE,
            direction = Direction.OUT,
            amount = 80_000L,
            accountId = 1L
        )
        val result = engine.classify(
            ctx = ctxOut.copy(amount = 80_000L, direction = Direction.IN, counterparty = "Andi"),
            rules = listOf(testRule(id = 7L, matchCp = "andi", settlementOf = 20L)),
            resolvedAccountId = 1L,
            loadAccount = { testAccount(it) },
            loadTransaction = { receivable },
            sumSettlements = { _, _ -> 0L }
        )
        assertEquals(TransactionStatus.CONFIRMED, result.status)
        assertEquals(TransactionType.RECEIVABLE, result.type)
        assertEquals(Direction.IN, result.direction)
        assertEquals(20L, result.linkedTransactionId)
    }

    @Test
    fun `inactive resolved or transfer target account prevents auto confirm`() = runTest {
        val active = mapOf(1L to testAccount(1L), 2L to testAccount(2L, isActive = false))
        val expenseRule = testRule(id = 1L, matchCp = "kopi", type = TransactionType.EXPENSE)
        val inactiveResolved = engine.classify(
            ctx = ctxOut,
            rules = listOf(expenseRule),
            resolvedAccountId = 1L,
            loadAccount = { if (it == 1L) testAccount(1L, isActive = false) else active[it] },
            loadTransaction = { null },
            sumSettlements = { _, _ -> 0L }
        )
        assertEquals(TransactionStatus.PENDING, inactiveResolved.status)

        val transferRule = testRule(
            id = 2L,
            matchCp = "kopi",
            type = TransactionType.TRANSFER,
            accountId = 1L,
            targetAccountId = 2L,
            status = TransactionStatus.PENDING
        )
        val inactiveTarget = engine.classify(
            ctx = ctxOut,
            rules = listOf(transferRule),
            resolvedAccountId = 1L,
            loadAccount = { active[it] },
            loadTransaction = { null },
            sumSettlements = { _, _ -> 0L }
        )
        assertEquals(TransactionStatus.PENDING, inactiveTarget.status)
        assertNull(inactiveTarget.targetAccountId)

        val confirmedTransferRule = transferRule.copy(assignStatus = TransactionStatus.CONFIRMED)
        val confirmedInactiveTarget = engine.classify(
            ctx = ctxOut,
            rules = listOf(confirmedTransferRule),
            resolvedAccountId = 1L,
            loadAccount = { active[it] },
            loadTransaction = { null },
            sumSettlements = { _, _ -> 0L }
        )
        assertEquals(TransactionStatus.PENDING, confirmedInactiveTarget.status)
        assertNull(confirmedInactiveTarget.targetAccountId)
    }

    private suspend fun classifyWith(
        ctx: RuleEngine.RuleContext,
        rules: List<RuleEntity>,
        resolvedAccountId: Long?
    ): RuleEngine.Classification = engine.classify(
        ctx = ctx,
        rules = rules,
        resolvedAccountId = resolvedAccountId,
        loadAccount = { testAccount(it) },
        loadTransaction = { null },
        sumSettlements = { _, _ -> 0L }
    )
}
