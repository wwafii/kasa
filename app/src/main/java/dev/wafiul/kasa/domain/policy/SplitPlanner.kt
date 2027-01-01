package dev.wafiul.kasa.domain.policy

import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.TransactionStatus

data class SplitChildInput(
    val amount: Long,
    val categoryId: Long? = null,
    val note: String? = null,
    val counterparty: String? = null
)

data class SplitPlan(
    val container: TransactionEntity,
    val children: List<TransactionEntity>
)

/**
 * Menyusun wadah split (`isSplitParent = true`, dikecualikan dari laporan) dan daftar
 * child leaf yang jumlahnya persis sama dengan nominal induk. Biaya transfer dialihkan
 * ke child pertama agar tetap terhitung di cashflow/saldo.
 */
object SplitPlanner {

    fun build(
        current: TransactionEntity,
        inputs: List<SplitChildInput>,
        now: Long
    ): SplitPlan {
        require(inputs.size >= 2) { "Split membutuhkan minimal 2 bagian" }
        require(current.status == TransactionStatus.CONFIRMED) { "Hanya transaksi CONFIRMED yang bisa dipecah" }
        require(!current.isSplitParent && current.parentTransactionId == null && current.linkedTransactionId == null) {
            "Transaksi ini tidak bisa dipecah"
        }

        val container = current.copy(
            isSplitParent = true,
            rawNotificationText = null,
            updatedAt = now
        )
        val children = inputs.mapIndexed { index, input ->
            current.copy(
                id = 0L,
                amount = input.amount,
                feeAmount = if (index == 0) current.feeAmount else 0L,
                categoryId = input.categoryId ?: current.categoryId,
                counterparty = input.counterparty ?: current.counterparty,
                note = input.note,
                status = TransactionStatus.CONFIRMED,
                parentTransactionId = current.id,
                isSplitParent = false,
                linkedTransactionId = null,
                isSettled = false,
                sourceNotificationKey = null,
                dedupHash = null,
                rawNotificationText = null,
                createdAt = now,
                updatedAt = now
            )
        }
        SplitValidator.requireValid(container, children)
        children.forEach(TransactionValidator::requireValid)
        return SplitPlan(container, children)
    }
}
