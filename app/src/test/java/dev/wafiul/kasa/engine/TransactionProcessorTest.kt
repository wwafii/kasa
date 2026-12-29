package dev.wafiul.kasa.engine

import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import dev.wafiul.kasa.engine.support.FakeEngineStore
import dev.wafiul.kasa.engine.support.testAccount
import dev.wafiul.kasa.engine.support.testRule
import dev.wafiul.kasa.engine.support.testTx
import dev.wafiul.kasa.parser.BankNotificationParser
import dev.wafiul.kasa.parser.ParserRegistry
import dev.wafiul.kasa.parser.bank.BcaParser
import dev.wafiul.kasa.parser.bank.GopayParser
import dev.wafiul.kasa.parser.model.NotificationPayload
import dev.wafiul.kasa.parser.model.ParseOutcome
import dev.wafiul.kasa.parser.model.ParseResult
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransactionProcessorTest {

    private class MutableClock(var nowMillis: Long) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = Instant.ofEpochMilli(nowMillis)
    }

    private class StubParser(
        override val packageName: String,
        private val handler: (NotificationPayload) -> ParseOutcome
    ) : BankNotificationParser {
        override val parserKey: String = "stub"
        override fun parse(payload: NotificationPayload): ParseOutcome = handler(payload)
    }

    private val t0 = 1_700_000_000_000L
    private val clock = MutableClock(t0)
    private val store = FakeEngineStore()

    private fun processorWith(
        pkg: String = "com.bca",
        parserKey: String = "bca",
        handler: (NotificationPayload) -> ParseOutcome
    ): TransactionProcessor = TransactionProcessor(
        parserRegistry = ParserRegistry(setOf(StubParser(pkg) { p -> handler(p) })),
        dedupEngine = DedupEngine(store),
        ruleEngine = RuleEngine(),
        store = store,
        clock = clock
    )

    private fun payload(
        key: String?,
        text: String = "Trx 50000",
        pkg: String = "com.bca",
        postedAt: Long = t0
    ): NotificationPayload = NotificationPayload(
        sourcePackage = pkg,
        notificationKey = key,
        postedAt = postedAt,
        text = text
    )

    private fun simpleResult(amount: Long = 50_000L, direction: Direction = Direction.OUT, cp: String? = "Toko A") =
        ParseResult(amount = amount, direction = direction, counterparty = cp, parserKey = "stub", rawText = "raw")

    @Test
    fun `unsupported package is ignored without writes`() = runTest {
        val processor = processorWith(pkg = "com.bca") { ParseOutcome.Success(simpleResult()) }
        val result = processor.process(payload(key = "k1", pkg = "com.whatsapp"))
        assertEquals(ProcessResult.UnsupportedPackage("com.whatsapp"), result)
        assertEquals(0, store.transactions.size)
        assertEquals(0, store.unparsedLogs.size)
    }

    @Test
    fun `NotTransaction stops without any database writes`() = runTest {
        val processor = processorWith { ParseOutcome.NotTransaction("otp_or_security_code") }
        val result = processor.process(payload(key = "k1"))
        assertEquals(ProcessResult.NotTransaction("otp_or_security_code"), result)
        assertEquals(0, store.transactions.size)
        assertEquals(0, store.unparsedInsertCount)
    }

    @Test
    fun `Failed writes unparsed_logs and same notificationKey does not duplicate log`() = runTest {
        val processor = processorWith {
            ParseOutcome.Failed("amount_not_found", it.content)
        }
        val first = processor.process(payload(key = "k1", text = "Format baru tanpa nominal"))
        assertTrue(first is ProcessResult.UnparsedLogged)
        first as ProcessResult.UnparsedLogged
        assertEquals("amount_not_found", first.reason)
        assertEquals(1, first.logId)
        assertEquals(1, store.unparsedLogs.size)
        val log = store.unparsedLogs.first()
        assertEquals("com.bca", log.sourcePackage)
        assertEquals("k1", log.sourceNotificationKey)
        assertEquals(t0, log.postedAt)
        assertEquals("amount_not_found", log.reason)
        assertEquals("Format baru tanpa nominal", log.rawText)
        assertEquals(64, log.payloadHash!!.length)
        assertEquals(false, log.isResolved)

        val second = processor.process(payload(key = "k1", text = "Edit teks lain"))
        assertEquals(ProcessResult.Duplicate(TransactionProcessor.REASON_DUPLICATE_UNPARSED_LOG), second)
        assertEquals(1, store.unparsedInsertCount)
    }

    @Test
    fun `Failed with null key still logs and does not false-dedup`() = runTest {
        val processor = processorWith { ParseOutcome.Failed("direction_not_found", it.content) }
        assertTrue(processor.process(payload(key = null)) is ProcessResult.UnparsedLogged)
        assertTrue(processor.process(payload(key = null)) is ProcessResult.UnparsedLogged)
        assertEquals(2, store.unparsedLogs.size)
    }

    @Test
    fun `dedup layer 1 blocks same notificationKey even when amount changes`() = runTest {
        var amount = 50_000L
        val processor = processorWith { ParseOutcome.Success(simpleResult(amount = amount)) }
        assertTrue(processor.process(payload(key = "k1")) is ProcessResult.Inserted)
        amount = 75_000L
        val second = processor.process(payload(key = "k1"))
        assertEquals(ProcessResult.Duplicate(DedupEngine.REASON_NOTIFICATION_KEY), second)
        assertEquals(1, store.transactions.size)
    }

    @Test
    fun `dedup layer 2 blocks 10s hash window then allows after window`() = runTest {
        val processor = processorWith { ParseOutcome.Success(simpleResult(amount = 32_000L, cp = "Kopi Kita")) }
        assertTrue(processor.process(payload(key = "k1", text = "one")) is ProcessResult.Inserted)

        clock.nowMillis = t0 + 10_000L
        val dup = processor.process(payload(key = "k2", text = "two", postedAt = t0 + 10_000L))
        assertEquals(ProcessResult.Duplicate(DedupEngine.REASON_HASH_WINDOW), dup)

        clock.nowMillis = t0 + 10_001L
        val after = processor.process(payload(key = "k3", text = "three", postedAt = t0 + 10_001L))
        assertTrue(after is ProcessResult.Inserted)
        assertEquals(2, store.transactions.size)
    }

    @Test
    fun `IGNORED rows still block duplicate hash within window`() = runTest {
        store.rules.add(
            testRule(id = 1L, matchCp = "toko a", type = TransactionType.EXPENSE, status = TransactionStatus.IGNORED)
        )
        val processor = processorWith { ParseOutcome.Success(simpleResult(amount = 25_000L, cp = "Toko A")) }
        val first = processor.process(payload(key = "k1"))
        assertTrue(first is ProcessResult.Inserted)
        assertEquals(TransactionStatus.IGNORED, (first as ProcessResult.Inserted).status)

        clock.nowMillis = t0 + 2_000L
        val second = processor.process(payload(key = "k2"))
        assertEquals(ProcessResult.Duplicate(DedupEngine.REASON_HASH_WINDOW), second)
    }

    @Test
    fun `unique index conflict final guard returns Duplicate without throwing A2`() = runTest {
        store.forceConflictOnNextInsert = true
        val processor = processorWith { ParseOutcome.Success(simpleResult()) }
        val result = processor.process(payload(key = "k1"))
        assertEquals(ProcessResult.Duplicate(TransactionProcessor.REASON_UNIQUE_INDEX), result)
        assertEquals(0, store.transactions.size)
    }

    @Test
    fun `ambiguous multi-account B3 stays PENDING even with matching rule then resolves via accountHint`() = runTest {
        store.accounts.addAll(
            listOf(
                testAccount(1L, sourcePackage = "com.bca", hint = "1111"),
                testAccount(2L, sourcePackage = "com.bca", hint = "2222")
            )
        )
        store.rules.add(testRule(id = 5L, matchCp = "toko", type = TransactionType.EXPENSE, categoryId = 9L))

        val processor = processorWith {
            ParseOutcome.Success(simpleResult(amount = 50_000L, direction = Direction.OUT, cp = "Toko A"))
        }
        val ambiguous = processor.process(
            NotificationPayload("com.bca", "k1", t0, text = "Pembayaran Rp 50.000 ke Toko A")
        )
        assertTrue(ambiguous is ProcessResult.Inserted)
        ambiguous as ProcessResult.Inserted
        assertEquals(TransactionStatus.PENDING, ambiguous.status)
        assertNull(ambiguous.ruleId)
        val ambiguousRow = store.findTransactionById(ambiguous.transactionId)!!
        assertNull(ambiguousRow.accountId)
        assertEquals(TransactionType.EXPENSE, ambiguousRow.type)

        clock.nowMillis = t0 + 11_000L
        val resolvedProcessor = TransactionProcessor(
            parserRegistry = ParserRegistry(
                setOf(
                    StubParser("com.bca") {
                        ParseOutcome.Success(
                            simpleResult(50_000L, Direction.OUT, "Toko A").copy(accountHint = "2222")
                        )
                    }
                )
            ),
            dedupEngine = DedupEngine(store),
            ruleEngine = RuleEngine(),
            store = store,
            clock = clock
        )
        val resolved = resolvedProcessor.process(
            payload(key = "k2", postedAt = t0 + 11_000L)
        )
        assertTrue(resolved is ProcessResult.Inserted)
        resolved as ProcessResult.Inserted
        assertEquals(TransactionStatus.CONFIRMED, resolved.status)
        assertEquals(5L, resolved.ruleId)
        val resolvedRow = store.findTransactionById(resolved.transactionId)!!
        assertEquals(2L, resolvedRow.accountId)
        assertEquals(9L, resolvedRow.categoryId)
    }

    @Test
    fun `myBCA package does not match account mapped only to BCA mobile package`() = runTest {
        store.accounts.add(testAccount(1L, sourcePackage = "com.bca"))
        val processor = TransactionProcessor(
            parserRegistry = ParserRegistry(setOf(BcaParser())),
            dedupEngine = DedupEngine(store),
            ruleEngine = RuleEngine(),
            store = store,
            clock = clock
        )
        val result = processor.process(
            NotificationPayload(
                sourcePackage = "com.bca.mybca.omni.android",
                notificationKey = "mybca-1",
                postedAt = t0,
                title = "myBCA",
                text = "Pembelian di Tokopedia senilai Rp 25.000 sukses via BCA"
            )
        )
        assertTrue(result is ProcessResult.Inserted)
        val row = store.findTransactionById((result as ProcessResult.Inserted).transactionId)!!
        assertNull(row.accountId)
        assertEquals(TransactionStatus.PENDING, row.status)
        assertEquals("com.bca.mybca.omni.android", row.sourcePackage)
    }

    @Test
    fun `TRANSFER rule keeps feeAmount and sets target account`() = runTest {
        store.accounts.addAll(
            listOf(testAccount(1L, sourcePackage = "com.bca"), testAccount(20L, sourcePackage = "com.gojek.gopay"))
        )
        store.rules.add(
            testRule(
                id = 3L,
                matchCp = "topup",
                type = TransactionType.TRANSFER,
                targetAccountId = 20L,
                categoryId = null
            )
        )
        val processor = processorWith {
            ParseOutcome.Success(
                ParseResult(
                    amount = 100_000L,
                    direction = Direction.OUT,
                    counterparty = "TopUp GoPay",
                    feeAmount = 1_000L,
                    parserKey = "bca",
                    rawText = "raw"
                )
            )
        }
        val result = processor.process(payload(key = "tf1", text = "Topup 100000"))
        assertTrue(result is ProcessResult.Inserted)
        val row = store.findTransactionById((result as ProcessResult.Inserted).transactionId)!!
        assertEquals(TransactionType.TRANSFER, row.type)
        assertEquals(TransactionStatus.CONFIRMED, row.status)
        assertEquals(100_000L, row.amount)
        assertEquals(1_000L, row.feeAmount)
        assertEquals(1L, row.accountId)
        assertEquals(20L, row.targetAccountId)
        assertTrue(dev.wafiul.kasa.domain.policy.TransactionValidator.isValid(row))
    }

    @Test
    fun `occurredAt uses parse result when present otherwise postedAt`() = runTest {
        val explicitTime = t0 - 5_000L
        val p1 = processorWith { ParseOutcome.Success(simpleResult().copy(occurredAt = explicitTime)) }
        val r1 = p1.process(payload(key = "t1", postedAt = t0)) as ProcessResult.Inserted
        val row1 = store.findTransactionById(r1.transactionId)!!
        assertEquals(explicitTime, row1.occurredAt)
        assertEquals(t0, row1.createdAt)

        val p2 = processorWith { ParseOutcome.Success(simpleResult(cp = "Lain").copy(occurredAt = null)) }
        val r2 = p2.process(payload(key = "t2", postedAt = t0 + 20_000L)) as ProcessResult.Inserted
        val row2 = store.findTransactionById(r2.transactionId)!!
        assertEquals(t0 + 20_000L, row2.occurredAt)
        assertEquals(t0, row2.createdAt)
    }

    @Test
    fun `settlement end to end refreshes isSettled atomically and falls back once settled`() = runTest {
        store.accounts.add(testAccount(1L, sourcePackage = "com.bca"))
        val debt = testTx(
            id = 100L,
            type = TransactionType.DEBT,
            direction = Direction.IN,
            status = TransactionStatus.CONFIRMED,
            amount = 100_000L,
            accountId = 1L,
            createdAt = t0 - 100_000L
        )
        store.transactions.add(debt)
        store.rules.add(testRule(id = 8L, matchCp = "budi", settlementOf = 100L))

        var amount = 40_000L
        val processor = processorWith {
            ParseOutcome.Success(
                ParseResult(
                    amount = amount,
                    direction = Direction.OUT,
                    counterparty = "Budi",
                    parserKey = "stub",
                    rawText = "raw"
                )
            )
        }

        val p1 = processor.process(payload(key = "s1", text = "Bayar hutang 40000")) as ProcessResult.Inserted
        assertEquals(TransactionStatus.CONFIRMED, p1.status)
        assertEquals(8L, p1.ruleId)
        val row1 = store.findTransactionById(p1.transactionId)!!
        assertEquals(TransactionType.DEBT, row1.type)
        assertEquals(Direction.OUT, row1.direction)
        assertEquals(100L, row1.linkedTransactionId)
        assertEquals(false, store.findTransactionById(100L)!!.isSettled)
        assertEquals(40_000L, store.sumConfirmedSettlements(100L, TransactionType.DEBT))

        clock.nowMillis = t0 + 11_000L
        amount = 60_000L
        val p2 = processor.process(payload(key = "s2", text = "Bayar hutang 60000")) as ProcessResult.Inserted
        assertEquals(TransactionStatus.CONFIRMED, p2.status)
        assertEquals(true, store.findTransactionById(100L)!!.isSettled)
        assertEquals(100_000L, store.sumConfirmedSettlements(100L, TransactionType.DEBT))

        clock.nowMillis = t0 + 22_000L
        amount = 10_000L
        val p3 = processor.process(payload(key = "s3", text = "Bayar hutang 10000")) as ProcessResult.Inserted
        assertEquals(TransactionStatus.PENDING, p3.status)
        assertNull(p3.ruleId)
        assertNull(store.findTransactionById(p3.transactionId)!!.linkedTransactionId)
        assertEquals(100_000L, store.sumConfirmedSettlements(100L, TransactionType.DEBT))
    }

    @Test
    fun `stale settlement rejected atomically by store falls back to PENDING without losing row`() = runTest {
        store.accounts.add(testAccount(1L, sourcePackage = "com.bca"))
        store.transactions.add(
            testTx(id = 100L, type = TransactionType.DEBT, direction = Direction.IN, amount = 50_000L, accountId = 1L)
        )
        store.rules.add(testRule(id = 9L, matchCp = "budi", settlementOf = 100L))
        store.forceRejectSettlementOnNextInsert = true

        val processor = processorWith {
            ParseOutcome.Success(
                ParseResult(amount = 50_000L, direction = Direction.OUT, counterparty = "Budi", parserKey = "stub", rawText = "r")
            )
        }
        val result = processor.process(payload(key = "s1"))
        assertTrue(result is ProcessResult.Inserted)
        result as ProcessResult.Inserted
        assertEquals(TransactionStatus.PENDING, result.status)
        assertNull(result.ruleId)
        val row = store.findTransactionById(result.transactionId)!!
        assertNull(row.linkedTransactionId)
        assertEquals(TransactionType.EXPENSE, row.type)
        assertEquals(false, store.findTransactionById(100L)!!.isSettled)
    }

    @Test
    fun `database exception returns Failed without raw text leak and CancellationException propagates`() = runTest {
        store.throwOnInsert = IllegalStateException("boom secret raw text")
        val processor = processorWith { ParseOutcome.Success(simpleResult()) }
        val result = processor.process(payload(key = "e1", text = "SECRET RAW BODY"))
        assertEquals(ProcessResult.Failed("IllegalStateException"), result)

        store.throwOnInsert = CancellationException("cancelled")
        var thrown = false
        try {
            processor.process(payload(key = "e2"))
        } catch (e: CancellationException) {
            thrown = true
        }
        assertTrue("CancellationException must propagate", thrown)
    }

    @Test
    fun `Mutex serializes 20 concurrent identical notifications B1`() = runTest {
        store.insertDelayMillis = 2L
        val processor = processorWith { ParseOutcome.Success(simpleResult()) }
        val results = coroutineScope {
            (1..20).map { async { processor.process(payload(key = "same-key", text = "Trx 50000")) } }
                .map { it.await() }
        }
        assertEquals(1, results.count { it is ProcessResult.Inserted })
        assertEquals(19, results.count { it is ProcessResult.Duplicate })
        assertEquals(1, store.transactions.size)
        assertEquals(1, store.txInsertAttempts)
    }

    @Test
    fun `Mutex serializes 20 concurrent distinct keys with identical hash`() = runTest {
        store.insertDelayMillis = 2L
        val processor = processorWith { ParseOutcome.Success(simpleResult()) }
        val results = coroutineScope {
            (1..20).map { i -> async { processor.process(payload(key = "key-$i")) } }.map { it.await() }
        }
        assertEquals(1, results.count { it is ProcessResult.Inserted })
        assertEquals(
            19,
            results.count { it is ProcessResult.Duplicate && it.reason == DedupEngine.REASON_HASH_WINDOW }
        )
        assertEquals(1, store.transactions.size)
    }

    @Test
    fun `real BcaParser and GopayParser work through Processor end to end`() = runTest {
        store.accounts.addAll(
            listOf(
                testAccount(1L, sourcePackage = "com.bca"),
                testAccount(2L, sourcePackage = "com.gojek.app")
            )
        )
        store.rules.add(
            testRule(id = 1L, matchPkg = "com.bca", matchCp = "tokopedia", type = TransactionType.EXPENSE, categoryId = 77L)
        )
        val processor = TransactionProcessor(
            parserRegistry = ParserRegistry(setOf(BcaParser(), GopayParser())),
            dedupEngine = DedupEngine(store),
            ruleEngine = RuleEngine(),
            store = store,
            clock = clock
        )

        val bcaResult = processor.process(
            NotificationPayload(
                sourcePackage = "com.bca",
                notificationKey = "real-bca-1",
                postedAt = t0,
                text = "Pembelian di Tokopedia senilai Rp 125,000 sukses via BCA"
            )
        )
        assertTrue(bcaResult is ProcessResult.Inserted)
        bcaResult as ProcessResult.Inserted
        assertEquals(TransactionStatus.CONFIRMED, bcaResult.status)
        assertEquals(1L, bcaResult.ruleId)
        val bcaRow = store.findTransactionById(bcaResult.transactionId)!!
        assertEquals(125_000L, bcaRow.amount)
        assertEquals(77L, bcaRow.categoryId)
        assertEquals("bca", bcaRow.parserKey)
        assertEquals("Pembelian di Tokopedia senilai Rp 125,000 sukses via BCA", bcaRow.rawNotificationText)

        clock.nowMillis = t0 + 20_000L
        val goPayResult = processor.process(
            NotificationPayload(
                sourcePackage = "com.gojek.app",
                notificationKey = "real-gopay-1",
                postedAt = t0 + 20_000L,
                title = "GoPay",
                text = "Pembayaran QRIS ke Kopi Kita berhasil sebesar Rp 32.000"
            )
        )
        assertTrue(goPayResult is ProcessResult.Inserted)
        goPayResult as ProcessResult.Inserted
        assertEquals(TransactionStatus.PENDING, goPayResult.status)
        val gopayRow = store.findTransactionById(goPayResult.transactionId)!!
        assertEquals(32_000L, gopayRow.amount)
        assertEquals(2L, gopayRow.accountId)
        assertEquals("gopay", gopayRow.parserKey)

        clock.nowMillis = t0 + 40_000L
        val otpResult = processor.process(
            NotificationPayload(
                sourcePackage = "com.bca",
                notificationKey = "real-bca-otp",
                postedAt = t0 + 40_000L,
                text = "Kode akses BCA mobile Anda adalah 123456. Rahasiakan kode ini."
            )
        )
        assertTrue("Unexpected OTP outcome: $otpResult", otpResult is ProcessResult.NotTransaction)
    }
}
