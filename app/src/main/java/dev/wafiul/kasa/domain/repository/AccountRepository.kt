package dev.wafiul.kasa.domain.repository

import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.domain.model.AccountBalance
import kotlinx.coroutines.flow.Flow

interface AccountRepository {
    fun observeAll(): Flow<List<AccountEntity>>

    fun observeBalances(): Flow<List<AccountBalance>>

    suspend fun save(account: AccountEntity): Long
}
