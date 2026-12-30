package dev.wafiul.kasa.data.repository

import dev.wafiul.kasa.data.local.db.KasaDatabase
import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.domain.repository.AccountRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

@Singleton
class RoomAccountRepository @Inject constructor(
    private val db: KasaDatabase
) : AccountRepository {

    override fun observeAll(): Flow<List<AccountEntity>> = db.accountDao().observeAll()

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
