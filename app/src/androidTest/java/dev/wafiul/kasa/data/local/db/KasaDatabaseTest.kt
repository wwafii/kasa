package dev.wafiul.kasa.data.local.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.AccountType
import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KasaDatabaseTest {

    private fun openDb(): KasaDatabase =
        Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            KasaDatabase::class.java
        ).allowMainThreadQueries().build()

    private suspend fun insertAccount(db: KasaDatabase, name: String): Long =
        db.accountDao().insert(
            AccountEntity(
                name = name,
                type = AccountType.BANK,
                createdAt = 0L,
                updatedAt = 0L
            )
        )

    @Test
    fun unique_source_notification_key_blocks_duplicate_but_allows_null() = runBlocking {
        val db = openDb()
        try {
            val accountId = insertAccount(db, "BCA")
            val now = 1_000L
            val tx = TransactionEntity(
                type = TransactionType.EXPENSE,
                status = TransactionStatus.CONFIRMED,
                direction = Direction.OUT,
                amount = 10_000L,
                occurredAt = now,
                createdAt = now,
                updatedAt = now,
                accountId = accountId,
                sourceNotificationKey = "pkg|1|notif"
            )
            assertEquals(tx.sourceNotificationKey, db.transactionDao().insert(tx))
            assertEquals(-1L, db.transactionDao().insert(tx))
            assertEquals(true, db.transactionDao().insert(tx.copy(sourceNotificationKey = null)) > 0)
            assertEquals(true, db.transactionDao().insert(tx.copy(sourceNotificationKey = null)) > 0)
        } finally {
            db.close()
        }
    }

    @Test
    fun transfer_fee_is_counted_in_expense_and_source_balance() = runBlocking {
        val db = openDb()
        try {
            val sourceId = insertAccount(db, "BCA")
            val targetId = insertAccount(db, "GoPay")
            val now = 1_000L
            db.transactionDao().insert(
                TransactionEntity(
                    type = TransactionType.TRANSFER,
                    status = TransactionStatus.CONFIRMED,
                    direction = Direction.OUT,
                    amount = 500_000L,
                    feeAmount = 2_500L,
                    occurredAt = now,
                    createdAt = now,
                    updatedAt = now,
                    accountId = sourceId,
                    targetAccountId = targetId
                )
            )

            assertEquals(-502_500L, db.transactionDao().observeAccountBalanceDelta(sourceId).first())
            assertEquals(500_000L, db.transactionDao().observeAccountBalanceDelta(targetId).first())
            assertEquals(2_500L, db.transactionDao().observeMonthlyCashflow(0L, 2_000L).first().expense)
            assertEquals(0L, db.transactionDao().observeMonthlyCashflow(0L, 2_000L).first().income)
        } finally {
            db.close()
        }
    }
}
