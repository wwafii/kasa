package dev.wafiul.kasa.data.repository

import dev.wafiul.kasa.data.local.db.KasaDatabase
import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.domain.model.AccountBalance
import dev.wafiul.kasa.domain.repository.AccountRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

@Singleton
class RoomAccountRepository @Inject constructor(
    private val db: KasaDatabase
) : AccountRepository {

    override fun observeAll(): Flow<List<AccountEntity>> = db.accountDao().observeAll()

    override fun observeBalances(): Flow<List<AccountBalance>> = combine(
        db.accountDao().observeAll(),
        db.transactionDao().observeAccountBalanceDeltas()
    ) { accounts, deltas ->
        val deltaById = deltas.associateBy { it.accountId }
        accounts.map { account ->
            AccountBalance(account, account.initialBalance + (deltaById[account.id]?.delta ?: 0L))
        }
    }

    override suspend fun save(account: AccountEntity): Long {
        require(account.name.isNotBlank()) { "Account name must not be blank" }
        require(account.initialBalance >= 0L) { "Initial balance must be non-negative" }
        return if (account.id == 0L) {
            db.accountDao().insert(account)
        } else {
            val updatedRows = db.accountDao().update(account)
            require(updatedRows > 0) { "Akun tidak ditemukan" }
            account.id
        }
    }
}
