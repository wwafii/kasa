package dev.wafiul.kasa.engine

import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.engine.support.FakeEngineStore
import dev.wafiul.kasa.engine.support.testTx
import dev.wafiul.kasa.parser.model.ParseResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DedupEngineTest {

    private val store = FakeEngineStore()
    private val engine = DedupEngine(store)

    @Test
    fun `hash follows sha256 of pkg direction amount counterpartyNorm accountHint`() {
        val hash = engine.computeHash(
            "com.bca",
            ParseResult(
                amount = 25_000L,
                direction = Direction.OUT,
                counterparty = "  Kopi   KITA ",
                accountHint = "****4321",
                parserKey = "bca",
                rawText = "raw"
            )
        )
        val expected = engine.computeHash("com.bca", Direction.OUT, 25_000L, "kopi kita", "4321")
        assertEquals(expected, hash)
        assertEquals(64, hash.length)
        assertNotEquals(hash, engine.computeHash("com.bca", Direction.IN, 25_000L, "kopi kita", "4321"))
        assertNotEquals(hash, engine.computeHash("com.gojek.gopay", Direction.OUT, 25_000L, "kopi kita", "4321"))
        assertNotEquals(hash, engine.computeHash("com.bca", Direction.OUT, 25_001L, "kopi kita", "4321"))
    }

    @Test
    fun `null fields become empty segments in hash`() {
        val a = engine.computeHash("com.bca", Direction.OUT, 10_000L, null, null)
        val b = engine.computeHash("com.bca", Direction.OUT, 10_000L, "   ", null)
        assertEquals(a, b)
    }

    @Test
    fun `layer 1 blocks notification key regardless of time window`() = runTest {
        store.transactions.add(
            testTx(id = 1L, createdAt = 0L, sourceKey = "pkg|key1", dedupHash = "old-hash")
        )
        val result = engine.check("pkg|key1", "brand-new-hash", 10_000_000L)
        assertEquals(DedupEngine.DedupResult.Duplicate(DedupEngine.REASON_NOTIFICATION_KEY), result)
    }

    @Test
    fun `layer 2 blocks hash inside inclusive 10 second window and allows after`() = runTest {
        val hash = "abc123"
        store.transactions.add(testTx(id = 1L, createdAt = 10_000L, dedupHash = hash, sourceKey = "k1"))

        assertEquals(
            DedupEngine.DedupResult.Duplicate(DedupEngine.REASON_HASH_WINDOW),
            engine.check("k2", hash, 20_000L)
        )
        assertEquals(DedupEngine.DedupResult.Unique, engine.check("k3", hash, 20_001L))
        assertEquals(DedupEngine.DedupResult.Unique, engine.check("k4", "other-hash", 15_000L))
    }

    @Test
    fun `ignored rows still block duplicates`() = runTest {
        store.transactions.add(
            testTx(id = 1L, createdAt = 10_000L, dedupHash = "h1", status = TransactionStatus.IGNORED, sourceKey = "k1")
        )
        val result = engine.check("k2", "h1", 12_000L)
        assertTrue(result is DedupEngine.DedupResult.Duplicate)
    }

    @Test
    fun `null or blank notification key skips layer 1 and uses layer 2`() = runTest {
        assertEquals(DedupEngine.DedupResult.Unique, engine.check(null, "h9", 50_000L))
        assertEquals(DedupEngine.DedupResult.Unique, engine.check("  ", "h9", 50_000L))
    }
}
