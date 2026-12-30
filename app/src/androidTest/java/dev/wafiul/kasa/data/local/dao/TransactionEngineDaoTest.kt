package dev.wafiul.kasa.data.local.dao

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.wafiul.kasa.data.local.db.KasaDatabase
import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.data.local.entity.UnparsedLogEntity
import dev.wafiul.kasa.domain.model.AccountType
import dev.wafiul.kasa.domain.policy.CategoryDefaults
import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TransactionEngineDaoTest {

    private fun openDb(): KasaDatabase =
        Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            KasaDatabase::class.java
        ).allowMainThreadQueries().build()

    private suspend fun insertAccount(db: KasaDatabase, name: String, pkg: String?, active: Boolean = true): Long =
        db.accountDao().insert(
            AccountEntity(
                name = name,
                type = AccountType.BANK,
                sourcePackage = pkg,
                isActive = active,
                createdAt = 0L,
                updatedAt = 0L
            )
        )

    private fun tx(
        type: TransactionType,
        status: TransactionStatus,
        direction: Direction,
        amount: Long,
        accountId: Long,
        key: String?,
        linkedId: Long? = null,
        createdAt: Long = 1_000L
    ) = TransactionEntity(
        type = type,
        status = status,
        direction = direction,
        amount = amount,
        occurredAt = createdAt,
        createdAt = createdAt,
        updatedAt = createdAt,
        accountId = accountId,
        sourceNotificationKey = key,
        linkedTransactionId = linkedId
    )

    @Test
    fun insertAutoTransaction_blocks_duplicate_key_and_allows_null() = runBlocking {
        val db = openDb()
        try {
            val accId = insertAccount(db, "BCA", "com.bca")
            val dao = db.transactionDao()
            val first = dao.insertAutoTransaction(tx(TransactionType.EXPENSE, TransactionStatus.PENDING, Direction.OUT, 10_000L, accId, "k1"))
            assertTrue(first > 0L)
            val dup = dao.insertAutoTransaction(tx(TransactionType.EXPENSE, TransactionStatus.PENDING, Direction.OUT, 10_000L, accId, "k1"))
            assertEquals(ROW_ID_DUPLICATE, dup)
            assertTrue(dao.insertAutoTransaction(tx(TransactionType.EXPENSE, TransactionStatus.PENDING, Direction.OUT, 10_000L, accId, null)) > 0L)
            assertTrue(dao.insertAutoTransaction(tx(TransactionType.EXPENSE, TransactionStatus.PENDING, Direction.OUT, 10_000L, accId, null)) > 0L)
        } finally {
            db.close()
        }
    }

    @Test
    fun insertAutoTransaction_settlement_refreshes_isSettled_atomically_and_caps_sum() = runBlocking {
        val db = openDb()
        try {
            val accId = insertAccount(db, "BCA", "com.bca")
            val dao = db.transactionDao()
            val debtId = dao.insert(
                tx(TransactionType.DEBT, TransactionStatus.CONFIRMED, Direction.IN, 100_000L, accId, null, createdAt = 10L)
            )

            val p1 = dao.insertAutoTransaction(
                tx(TransactionType.DEBT, TransactionStatus.CONFIRMED, Direction.OUT, 40_000L, accId, "s1", linkedId = debtId)
            )
            assertTrue(p1 > 0L)
            assertFalse(dao.findById(debtId)!!.isSettled)
            assertEquals(40_000L, dao.sumConfirmedSettlements(debtId, TransactionType.DEBT))
            assertEquals(60_000L, dao.observeOutstanding(TransactionType.DEBT).first())

            dao.insert(
                tx(TransactionType.DEBT, TransactionStatus.PENDING, Direction.OUT, 50_000L, accId, "s-pending", linkedId = debtId)
            )
            assertEquals(40_000L, dao.sumConfirmedSettlements(debtId, TransactionType.DEBT))
            dao.refreshSettlementState(debtId, 99_000L)
            assertFalse(dao.findById(debtId)!!.isSettled)

            val overpay = dao.insertAutoTransaction(
                tx(TransactionType.DEBT, TransactionStatus.CONFIRMED, Direction.OUT, 60_001L, accId, "s-over", linkedId = debtId)
            )
            assertEquals(ROW_ID_REJECTED_SETTLEMENT, overpay)
            assertFalse(dao.findById(debtId)!!.isSettled)

            val p2 = dao.insertAutoTransaction(
                tx(TransactionType.DEBT, TransactionStatus.CONFIRMED, Direction.OUT, 60_000L, accId, "s2", linkedId = debtId)
            )
            assertTrue(p2 > 0L)
            assertTrue(dao.findById(debtId)!!.isSettled)
            assertEquals(100_000L, dao.sumConfirmedSettlements(debtId, TransactionType.DEBT))

            val wrongDir = dao.insertAutoTransaction(
                tx(TransactionType.DEBT, TransactionStatus.CONFIRMED, Direction.IN, 5_000L, accId, "s-dir", linkedId = debtId)
            )
            assertEquals(ROW_ID_REJECTED_SETTLEMENT, wrongDir)
        } finally {
            db.close()
        }
    }

    @Test
    fun new_dao_queries_filter_active_package_and_unparsed_key() = runBlocking {
        val db = openDb()
        try {
            insertAccount(db, "BCA Mobile", "com.bca", active = true)
            insertAccount(db, "BCA Inactive", "com.bca", active = false)
            insertAccount(db, "myBCA", "com.bca.mybca.omni.android", active = true)

            val bcaAccounts = db.accountDao().findActiveBySourcePackage("com.bca")
            assertEquals(1, bcaAccounts.size)
            assertEquals("BCA Mobile", bcaAccounts.first().name)

            assertFalse(db.unparsedLogDao().existsByNotificationKey("n1"))
            db.unparsedLogDao().insert(
                UnparsedLogEntity(
                    sourcePackage = "com.bca",
                    sourceNotificationKey = "n1",
                    postedAt = 1L,
                    rawText = "abc",
                    reason = "amount_not_found"
                )
            )
            assertTrue(db.unparsedLogDao().existsByNotificationKey("n1"))
        } finally {
            db.close()
        }
    }

    @Test
    fun insertAutoTransaction_validates_non_settlement_rows() = runBlocking {
        val db = openDb()
        try {
            val accId = insertAccount(db, "BCA", "com.bca")
            val invalid = runCatching {
                db.transactionDao().insertAutoTransaction(
                    tx(TransactionType.EXPENSE, TransactionStatus.CONFIRMED, Direction.IN, 10_000L, accId, "bad")
                )
            }
            assertTrue(invalid.exceptionOrNull() is IllegalArgumentException)
        } finally {
            db.close()
        }
    }

    @Test
    fun confirmPending_is_atomic_idempotent_and_caps_settlement() = runBlocking {
        val db = openDb()
        try {
            val accId = insertAccount(db, "BCA", "com.bca")
            val dao = db.transactionDao()
            val debtId = dao.insert(
                tx(TransactionType.DEBT, TransactionStatus.CONFIRMED, Direction.IN, 100_000L, accId, null, createdAt = 10L)
            )
            val pendingId = dao.insert(
                tx(TransactionType.EXPENSE, TransactionStatus.PENDING, Direction.OUT, 40_000L, accId, "p1", createdAt = 20L)
            )

            val invalid = dao.confirmPending(
                id = pendingId,
                type = TransactionType.EXPENSE,
                direction = Direction.IN,
                accountId = accId,
                targetAccountId = null,
                categoryId = null,
                feeAmount = 0L,
                linkedTransactionId = null,
                now = 30L
            )
            assertEquals(CONFIRM_INVALID, invalid)

            val confirmed = dao.confirmPending(
                id = pendingId,
                type = TransactionType.DEBT,
                direction = Direction.OUT,
                accountId = accId,
                targetAccountId = null,
                categoryId = null,
                feeAmount = 0L,
                linkedTransactionId = debtId,
                now = 31L
            )
            assertEquals(CONFIRM_SUCCESS, confirmed)
            assertEquals(TransactionStatus.CONFIRMED, dao.findById(pendingId)!!.status)
            assertEquals(40_000L, dao.sumConfirmedSettlements(debtId, TransactionType.DEBT))
            assertFalse(dao.findById(debtId)!!.isSettled)

            val duplicateAttempt = dao.confirmPending(
                id = pendingId,
                type = TransactionType.EXPENSE,
                direction = Direction.OUT,
                accountId = accId,
                targetAccountId = null,
                categoryId = null,
                feeAmount = 0L,
                linkedTransactionId = null,
                now = 32L
            )
            assertEquals(CONFIRM_ALREADY_RESOLVED, duplicateAttempt)
            assertEquals(CONFIRM_NOT_FOUND, dao.confirmPending(999L, TransactionType.EXPENSE, Direction.OUT, accId, null, null, 0L, null, 33L))

            val overpayId = dao.insert(
                tx(TransactionType.EXPENSE, TransactionStatus.PENDING, Direction.OUT, 60_001L, accId, "p2", createdAt = 34L)
            )
            assertEquals(
                CONFIRM_REJECTED_SETTLEMENT,
                dao.confirmPending(overpayId, TransactionType.DEBT, Direction.OUT, accId, null, null, 0L, debtId, 35L)
            )
            assertEquals(TransactionStatus.PENDING, dao.findById(overpayId)!!.status)

            val finalPayId = dao.insert(
                tx(TransactionType.EXPENSE, TransactionStatus.PENDING, Direction.OUT, 60_000L, accId, "p3", createdAt = 36L)
            )
            assertEquals(
                CONFIRM_SUCCESS,
                dao.confirmPending(finalPayId, TransactionType.DEBT, Direction.OUT, accId, null, null, 0L, debtId, 37L)
            )
            assertTrue(dao.findById(debtId)!!.isSettled)
        } finally {
            db.close()
        }
    }

    @Test
    fun seedDefaultsIfEmpty_is_idempotent() = runBlocking {
        val db = openDb()
        try {
            val dao = db.categoryDao()
            assertTrue(dao.observeActive().first().isEmpty())
            dao.seedDefaultsIfEmpty(CategoryDefaults.entries)
            val seeded = dao.observeActive().first()
            assertEquals(CategoryDefaults.entries.size, seeded.size)
            assertTrue(seeded.all { it.isSystem && it.isActive })
            dao.seedDefaultsIfEmpty(CategoryDefaults.entries)
            assertEquals(seeded.size, dao.observeActive().first().size)
        } finally {
            db.close()
        }
    }
}
