package dev.wafiul.kasa.domain.policy

import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.AccountType
import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TriageActionPolicyTest {

    private fun account(id: Long, pkg: String? = "com.bca", active: Boolean = true) = AccountEntity(
        id = id,
        name = "Account $id",
        type = AccountType.BANK,
        sourcePackage = pkg,
        isActive = active,
        createdAt = 0L,
        updatedAt = 0L
    )

    private fun tx(
        direction: Direction = Direction.OUT,
        amount: Long = 50_000L,
        accountId: Long? = 1L,
        counterparty: String? = "Kopi Kenangan",
        status: TransactionStatus = TransactionStatus.PENDING,
        feeAmount: Long = 0L
    ) = TransactionEntity(
        id = 100L,
        type = if (direction == Direction.OUT) TransactionType.EXPENSE else TransactionType.INCOME,
        status = status,
        direction = direction,
        amount = amount,
        feeAmount = feeAmount,
        occurredAt = 1_000L,
        createdAt = 1_000L,
        updatedAt = 1_000L,
        accountId = accountId,
        counterparty = counterparty,
        sourcePackage = "com.bca"
    )

    @Test
    fun options_out_has_three_buttons_and_swaps_third_for_debt_settlement() {
        val out = tx()
        assertEquals(
            listOf(
                TriageAction.CONFIRM_EXPENSE,
                TriageAction.CONFIRM_TRANSFER,
                TriageAction.CONFIRM_RECEIVABLE
            ),
            TriageActionPolicy.options(out, null).map { it.action }
        )
        assertEquals(
            listOf(
                TriageAction.CONFIRM_EXPENSE,
                TriageAction.CONFIRM_TRANSFER,
                TriageAction.SETTLE_DEBT
            ),
            TriageActionPolicy.options(
                out,
                SmartSwapCandidate(7L, TransactionType.DEBT, "Kopi Kenangan", 50_000L, 1L)
            ).map { it.action }
        )
    }

    @Test
    fun options_in_has_three_buttons_and_swaps_third_for_receivable_settlement() {
        val incoming = tx(direction = Direction.IN)
        assertEquals(
            listOf(
                TriageAction.CONFIRM_INCOME,
                TriageAction.CONFIRM_TRANSFER,
                TriageAction.CONFIRM_DEBT
            ),
            TriageActionPolicy.options(incoming, null).map { it.action }
        )
        assertEquals(
            listOf(
                TriageAction.CONFIRM_INCOME,
                TriageAction.CONFIRM_TRANSFER,
                TriageAction.SETTLE_RECEIVABLE
            ),
            TriageActionPolicy.options(
                incoming,
                SmartSwapCandidate(9L, TransactionType.RECEIVABLE, "Kopi Kenangan", 50_000L, 1L)
            ).map { it.action }
        )
    }

    @Test
    fun options_ignore_swap_of_wrong_type() {
        val out = tx()
        assertEquals(
            TriageAction.CONFIRM_RECEIVABLE,
            TriageActionPolicy.options(
                out,
                SmartSwapCandidate(9L, TransactionType.RECEIVABLE, "Kopi Kenangan", 50_000L, 1L)
            ).last().action
        )
    }

    @Test
    fun simple_actions_confirm_with_valid_direction_and_clear_fee() {
        val incoming = tx(direction = Direction.IN, feeAmount = 2_000L)
        val decision = TriageActionPolicy.resolve(
            transaction = incoming,
            action = TriageAction.CONFIRM_INCOME,
            activeAccounts = listOf(account(1L)),
            swap = null,
            now = 5_000L
        )
        assertTrue(decision is TriageDecision.Approved)
        val updated = (decision as TriageDecision.Approved).updated
        assertEquals(TransactionType.INCOME, updated.type)
        assertEquals(TransactionStatus.CONFIRMED, updated.status)
        assertEquals(Direction.IN, updated.direction)
        assertEquals(0L, updated.feeAmount)
        assertEquals(5_000L, updated.updatedAt)
        assertNull(decision.rule)
    }

    @Test
    fun debt_and_receivable_actions_use_their_accounting_directions() {
        val out = tx()
        val receivable = TriageActionPolicy.resolve(out, TriageAction.CONFIRM_RECEIVABLE, listOf(account(1L)), null, 2L)
        assertTrue(receivable is TriageDecision.Approved)
        assertEquals(Direction.OUT, (receivable as TriageDecision.Approved).updated.direction)
        assertEquals(TransactionType.RECEIVABLE, receivable.updated.type)

        val incoming = tx(direction = Direction.IN)
        val debt = TriageActionPolicy.resolve(incoming, TriageAction.CONFIRM_DEBT, listOf(account(1L)), null, 2L)
        assertTrue(debt is TriageDecision.Approved)
        assertEquals(Direction.IN, (debt as TriageDecision.Approved).updated.direction)
        assertEquals(TransactionType.DEBT, debt.updated.type)
    }

    @Test
    fun transfer_out_keeps_fee_and_resolves_unique_target() {
        val out = tx(feeAmount = 2_500L)
        val decision = TriageActionPolicy.resolve(
            out,
            TriageAction.CONFIRM_TRANSFER,
            listOf(account(1L), account(2L), account(3L, pkg = "com.gojek.app")),
            null,
            9L
        )
        assertTrue(decision is TriageDecision.Approved)
        val updated = (decision as TriageDecision.Approved).updated
        assertEquals(TransactionType.TRANSFER, updated.type)
        assertEquals(Direction.OUT, updated.direction)
        assertEquals(1L, updated.accountId)
        assertEquals(2L, updated.targetAccountId)
        assertEquals(2_500L, updated.feeAmount)
    }

    @Test
    fun transfer_in_flips_direction_and_uses_other_account_as_source() {
        val incoming = tx(direction = Direction.IN, feeAmount = 1_000L)
        val decision = TriageActionPolicy.resolve(
            incoming,
            TriageAction.CONFIRM_TRANSFER,
            listOf(account(1L), account(2L)),
            null,
            9L
        )
        assertTrue(decision is TriageDecision.Approved)
        val updated = (decision as TriageDecision.Approved).updated
        assertEquals(TransactionType.TRANSFER, updated.type)
        assertEquals(Direction.OUT, updated.direction)
        assertEquals(2L, updated.accountId)
        assertEquals(1L, updated.targetAccountId)
        assertEquals(1_000L, updated.feeAmount)
    }

    @Test
    fun transfer_is_rejected_when_source_or_target_is_ambiguous() {
        val out = tx()
        val ambiguousTarget = TriageActionPolicy.resolve(
            out,
            TriageAction.CONFIRM_TRANSFER,
            listOf(account(1L), account(2L), account(3L)),
            null,
            9L
        )
        assertEquals(
            TriageDecision.Rejected(TriageRejection.AmbiguousTransfer),
            ambiguousTarget
        )

        val incoming = tx(direction = Direction.IN)
        val noSamePackageSource = TriageActionPolicy.resolve(
            incoming,
            TriageAction.CONFIRM_TRANSFER,
            listOf(account(1L), account(2L, pkg = "com.gojek.app")),
            null,
            9L
        )
        assertEquals(TriageDecision.Rejected(TriageRejection.AmbiguousTransfer), noSamePackageSource)
    }

    @Test
    fun settlement_actions_link_original_and_keep_expected_direction() {
        val out = tx()
        val settleDebt = TriageActionPolicy.resolve(
            transaction = out,
            action = TriageAction.SETTLE_DEBT,
            activeAccounts = listOf(account(1L)),
            swap = SmartSwapCandidate(7L, TransactionType.DEBT, "Kopi Kenangan", 50_000L, 1L),
            now = 10L
        )
        assertTrue(settleDebt is TriageDecision.Approved)
        val updatedDebt = (settleDebt as TriageDecision.Approved).updated
        assertEquals(TransactionType.DEBT, updatedDebt.type)
        assertEquals(Direction.OUT, updatedDebt.direction)
        assertEquals(7L, updatedDebt.linkedTransactionId)
        assertEquals(0L, updatedDebt.feeAmount)

        val incoming = tx(direction = Direction.IN)
        val settleReceivable = TriageActionPolicy.resolve(
            transaction = incoming,
            action = TriageAction.SETTLE_RECEIVABLE,
            activeAccounts = listOf(account(1L)),
            swap = SmartSwapCandidate(8L, TransactionType.RECEIVABLE, "Kopi Kenangan", 50_000L, 1L),
            now = 10L
        )
        assertTrue(settleReceivable is TriageDecision.Approved)
        assertEquals(8L, (settleReceivable as TriageDecision.Approved).updated.linkedTransactionId)
        assertEquals(Direction.IN, settleReceivable.updated.direction)
    }

    @Test
    fun settlement_action_rejects_missing_or_mismatched_swap() {
        val decision = TriageActionPolicy.resolve(
            tx(),
            TriageAction.SETTLE_DEBT,
            listOf(account(1L)),
            SmartSwapCandidate(7L, TransactionType.RECEIVABLE, "Kopi Kenangan", 50_000L, 1L),
            10L
        )
        assertEquals(TriageDecision.Rejected(TriageRejection.InvalidSettlement), decision)
    }

    @Test
    fun rejections_for_non_pending_and_missing_account() {
        val resolved = tx(status = TransactionStatus.CONFIRMED)
        assertEquals(
            TriageDecision.Rejected(TriageRejection.AlreadyResolved),
            TriageActionPolicy.resolve(resolved, TriageAction.CONFIRM_EXPENSE, listOf(account(1L)), null, 1L)
        )
        assertEquals(
            TriageDecision.Rejected(TriageRejection.AccountRequired),
            TriageActionPolicy.resolve(tx(accountId = null), TriageAction.CONFIRM_EXPENSE, listOf(account(1L)), null, 1L)
        )
    }

    @Test
    fun direction_mismatch_action_is_rejected() {
        assertEquals(
            TriageDecision.Rejected(TriageRejection.InvalidClassification),
            TriageActionPolicy.resolve(tx(), TriageAction.CONFIRM_INCOME, listOf(account(1L)), null, 1L)
        )
    }

    @Test
    fun selectSmartSwap_prioritizes_counterparty_and_amount_match() {
        val out = tx(amount = 50_000L, counterparty = "Kopi Kenangan")
        val amountOnly = txOriginal(id = 1L, amount = 50_000L, counterparty = "Lain", occurredAt = 9_000L)
        val counterpartyOnly = txOriginal(id = 2L, amount = 100_000L, counterparty = "kopi   kenangan", occurredAt = 1_000L)
        val exact = txOriginal(id = 3L, amount = 50_000L, counterparty = "KOPI KENANGAN", occurredAt = 500L)

        val selected = TriageActionPolicy.selectSmartSwap(out, listOf(amountOnly, counterpartyOnly, exact))
        assertEquals(3L, selected?.originalId)
    }

    @Test
    fun selectSmartSwap_is_deterministic_and_ignores_ineligible_candidates() {
        val incoming = tx(direction = Direction.IN, amount = 20_000L, counterparty = "Budi")
        val older = txOriginal(id = 4L, type = TransactionType.RECEIVABLE, amount = 20_000L, counterparty = "Budi", occurredAt = 100L)
        val newer = txOriginal(id = 5L, type = TransactionType.RECEIVABLE, amount = 20_000L, counterparty = "Budi", occurredAt = 200L)
        val settled = older.copy(isSettled = true)
        val wrongType = txOriginal(id = 6L, type = TransactionType.DEBT, amount = 20_000L, counterparty = "Budi", occurredAt = 300L)
        val tooSmall = older.copy(id = 7L, amount = 10_000L)

        assertEquals(
            5L,
            TriageActionPolicy.selectSmartSwap(incoming, listOf(settled, wrongType, tooSmall, older, newer))?.originalId
        )
        assertNull(TriageActionPolicy.selectSmartSwap(incoming, listOf(settled, wrongType, tooSmall)))
    }

    @Test
    fun save_rule_uses_counterparty_keyword_or_exact_amount() {
        val out = tx(counterparty = "Kopi Kenangan")
        val approved = TriageActionPolicy.resolve(
            out,
            TriageAction.CONFIRM_EXPENSE,
            listOf(account(1L)),
            null,
            12L,
            saveRule = true
        ) as TriageDecision.Approved
        val rule = requireNotNull(approved.rule)
        assertEquals("com.bca", rule.matchSourcePackage)
        assertEquals(Direction.OUT, rule.matchDirection)
        assertEquals("kopi kenangan", rule.matchCounterpartyContains)
        assertNull(rule.matchAmountExact)
        assertEquals(TransactionType.EXPENSE, rule.assignType)
        assertEquals(1L, rule.assignAccountId)

        val noCounterparty = TriageActionPolicy.resolve(
            out.copy(counterparty = null),
            TriageAction.CONFIRM_EXPENSE,
            listOf(account(1L)),
            null,
            12L,
            saveRule = true
        ) as TriageDecision.Approved
        assertEquals(50_000L, requireNotNull(noCounterparty.rule).matchAmountExact)
    }

    @Test
    fun save_rule_is_skipped_for_direction_flipped_transfer() {
        val incoming = tx(direction = Direction.IN)
        val approved = TriageActionPolicy.resolve(
            incoming,
            TriageAction.CONFIRM_TRANSFER,
            listOf(account(1L), account(2L)),
            null,
            12L,
            saveRule = true
        ) as TriageDecision.Approved
        assertNull(approved.rule)
    }

    private fun txOriginal(
        id: Long,
        type: TransactionType = TransactionType.DEBT,
        amount: Long,
        counterparty: String?,
        occurredAt: Long,
        isSettled: Boolean = false
    ) = TransactionEntity(
        id = id,
        type = type,
        status = TransactionStatus.CONFIRMED,
        direction = if (type == TransactionType.DEBT) Direction.IN else Direction.OUT,
        amount = amount,
        occurredAt = occurredAt,
        createdAt = occurredAt,
        updatedAt = occurredAt,
        accountId = 1L,
        counterparty = counterparty,
        isSettled = isSettled
    )
}
