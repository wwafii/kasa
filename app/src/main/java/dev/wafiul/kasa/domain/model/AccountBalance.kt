package dev.wafiul.kasa.domain.model

import dev.wafiul.kasa.data.local.entity.AccountEntity

data class AccountBalance(
    val account: AccountEntity,
    val balance: Long
)
