package dev.wafiul.kasa.domain.repository

import dev.wafiul.kasa.data.local.entity.AccountEntity
import kotlinx.coroutines.flow.Flow

interface AccountRepository {
    fun observeAll(): Flow<List<AccountEntity>>

    suspend fun save(account: AccountEntity): Long
}
