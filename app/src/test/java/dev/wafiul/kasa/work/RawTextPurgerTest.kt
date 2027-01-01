package dev.wafiul.kasa.work

import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class RawTextPurgerTest {

    @Test
    fun purge_uses_retention_days_to_compute_cutoff_and_clears_both_tables() = runTest {
        val now = Instant.parse("2026-01-20T00:00:00Z")
        val store = FakePurgeStore()
        val purger = RawTextPurger(store, flowOf(7), Clock.fixed(now, ZoneOffset.UTC))

        val report = purger.purge()

        val expectedCutoff = now.toEpochMilli() - TimeUnit.DAYS.toMillis(7L)
        assertEquals(expectedCutoff, report.cutoff)
        assertEquals(expectedCutoff, store.transactionCutoff)
        assertEquals(now.toEpochMilli(), store.transactionNow)
        assertEquals(expectedCutoff, store.unparsedCutoff)
        assertEquals(3, report.transactionsCleared)
        assertEquals(2, report.unparsedLogsCleared)
    }

    @Test
    fun purge_clamps_invalid_retention_to_safe_bounds() = runTest {
        val now = Instant.parse("2026-01-20T00:00:00Z")
        val store = FakePurgeStore()
        val purger = RawTextPurger(store, flowOf(0), Clock.fixed(now, ZoneOffset.UTC))

        val report = purger.purge()

        assertEquals(now.toEpochMilli() - TimeUnit.DAYS.toMillis(1L), report.cutoff)
    }

    private class FakePurgeStore : RawTextPurgeStore {
        var transactionCutoff: Long? = null
        var transactionNow: Long? = null
        var unparsedCutoff: Long? = null

        override suspend fun purgeTransactionRawText(cutoff: Long, now: Long): Int {
            transactionCutoff = cutoff
            transactionNow = now
            return 3
        }

        override suspend fun purgeUnparsedRawText(cutoff: Long): Int {
            unparsedCutoff = cutoff
            return 2
        }
    }
}
