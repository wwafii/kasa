package dev.wafiul.kasa.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.wafiul.kasa.data.local.db.KasaDatabase
import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.domain.model.AccountType
import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
            val repo = RoomTransactionRepository(db, triageRepository)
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
}
