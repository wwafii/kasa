package dev.wafiul.kasa.domain.policy

import dev.wafiul.kasa.data.local.entity.CategoryEntity
import dev.wafiul.kasa.domain.model.TransactionType

object CategoryDefaults {
    val entries: List<CategoryEntity> = listOf(
        default("Makanan & Minuman", TransactionType.EXPENSE, "restaurant", "expense"),
        default("Transportasi", TransactionType.EXPENSE, "directions_car", "expense"),
        default("Belanja", TransactionType.EXPENSE, "shopping_bag", "expense"),
        default("Tagihan & Utilitas", TransactionType.EXPENSE, "receipt_long", "expense"),
        default("Kesehatan", TransactionType.EXPENSE, "local_hospital", "expense"),
        default("Hiburan", TransactionType.EXPENSE, "movie", "expense"),
        default("Pendidikan", TransactionType.EXPENSE, "school", "expense"),
        default("Lainnya", TransactionType.EXPENSE, "more_horiz", "expense"),
        default("Gaji", TransactionType.INCOME, "payments", "income"),
        default("Bonus", TransactionType.INCOME, "card_giftcard", "income"),
        default("Investasi", TransactionType.INCOME, "trending_up", "income"),
        default("Pemasukan Lainnya", TransactionType.INCOME, "more_horiz", "income"),
        default("Pindah Saldo", TransactionType.TRANSFER, "swap_horiz", "transfer"),
        default("Pinjaman", TransactionType.DEBT, "account_balance_wallet", "pending"),
        default("Piutang", TransactionType.RECEIVABLE, "handshake", "pending")
    )

    private fun default(
        name: String,
        type: TransactionType,
        iconKey: String,
        colorToken: String
    ): CategoryEntity = CategoryEntity(
        name = name,
        type = type,
        iconKey = iconKey,
        colorToken = colorToken,
        isSystem = true,
        isActive = true
    )
}
