package dev.wafiul.kasa.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.wafiul.kasa.data.local.db.KasaDatabase
import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.AccountType
import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.LoanItem
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomTransactionRepositoryTest {

    private val clock: Clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC)

    @Test
    fun insertManual_clears_notification_metadata_and_persists_confirmed() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            KasaDatabase::class.java
        ).allowMainThreadQueries().build()
        try {
            val accountId = db.accountDao().insert(
                AccountEntity(
                    name = "BCA",
                    type = AccountType.BANK,
                    sourcePackage = "com.bca",
                    createdAt = 0L,
                    updatedAt = 0L
                )
            )
            val triageRepository = TriageRepository(RoomTriageStore(db), clock)
            val repo = RoomTransactionRepository(db, triageRepository, java.time.Clock.systemUTC())
            val id = repo.insertManual(
                TransactionEntity(
                    type = TransactionType.EXPENSE,
                    status = TransactionStatus.PENDING,
                    direction = Direction.OUT,
                    amount = 27_000L,
                    occurredAt = 100L,
                    createdAt = 100L,
                    updatedAt = 100L,
                    accountId = accountId,
                    rawNotificationText = "rahasia",
                    sourceNotificationKey = "k-manual",
                    sourcePackage = "com.bca"
                )
            )
            assertTrue(id > 0L)
            val stored = db.transactionDao().findById(id)!!
            assertEquals(TransactionStatus.CONFIRMED, stored.status)
            assertNull(stored.rawNotificationText)
            assertNull(stored.sourceNotificationKey)
            assertNull(stored.sourcePackage)
        } finally {
            db.close()
        }
    }

    @Test
    fun findOpenTargets_and_recordSettlement_update_remaining_and_isSettled() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            KasaDatabase::class.java
        ).allowMainThreadQueries().build()
        try {
            val accountId = db.accountDao().insert(
                AccountEntity(
                    name = "BCA",
                    type = AccountType.BANK,
                    createdAt = 0L,
                    updatedAt = 0L
                )
            )
            val originalId = db.transactionDao().insert(
                TransactionEntity(
                    type = TransactionType.DEBT,
                    status = TransactionStatus.CONFIRMED,
                    direction = Direction.OUT,
                    amount = 100_000L,
                    occurredAt = 0L,
                    createdAt = 0L,
                    updatedAt = 0L,
                    accountId = accountId,
                    counterparty = "Andi"
                )
            )
            val triageRepository = TriageRepository(RoomTriageStore(db), clock)
            val repo = RoomTransactionRepository(db, triageRepository, java.time.Clock.systemUTC())

            val initial: List<LoanItem> = repo.findOpenTargets(TransactionType.DEBT)
            assertEquals(1, initial.size)
            assertEquals(100_000L, initial.first().remaining)

            assertTrue(repo.recordSettlement(originalId, 40_000L, accountId, 100L))
            val partial: List<LoanItem> = repo.findOpenTargets(TransactionType.DEBT)
            assertEquals(60_000L, partial.first().remaining)
            assertEquals(40_000L, partial.first().paid)

            assertFalse(repo.recordSettlement(originalId, 90_000L, accountId, 200L))
            assertTrue(repo.recordSettlement(originalId, 60_000L, accountId, 300L))
            assertTrue(repo.findOpenTargets(TransactionType.DEBT).isEmpty())
            assertTrue(db.transactionDao().findById(originalId)!!.isSettled)
        } finally {
            db.close()
        }
    }
}
