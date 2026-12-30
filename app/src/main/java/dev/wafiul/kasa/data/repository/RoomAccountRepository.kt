package dev.wafiul.kasa.data.repository

import dev.wafiul.kasa.data.local.db.KasaDatabase
import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.domain.model.AccountBalance
import dev.wafiul.kasa.domain.repository.AccountRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class RoomAccountRepository @Inject constructor(
    private val db: KasaDatabase
) : AccountRepository {

    override fun observeAll(): Flow<List<AccountEntity>> = db.accountDao().observeAll()

    override fun observeBalances(): Flow<List<AccountBalance>> = observeAll().flatMapLatest { accounts ->
        if (accounts.isEmpty()) {
            flowOf(emptyList())
        } else {
            combine(
                accounts.map { account ->
                    db.transactionDao().observeAccountBalanceDelta(account.id).map { delta ->
                        AccountBalance(account, account.initialBalance + delta)
                    }
                }
            ) { balances -> balances.toList() }
        }
    }

    override suspend fun save(account: AccountEntity): Long {
        require(account.name.isNotBlank()) { "Account name must not be blank" }
        require(account.initialBalance >= 0L) { "Initial balance must be non-negative" }
        return if (account.id == 0L) {
            db.accountDao().insert(account)
        } else {
            db.accountDao().update(account)
            account.id
        }
    }
}
