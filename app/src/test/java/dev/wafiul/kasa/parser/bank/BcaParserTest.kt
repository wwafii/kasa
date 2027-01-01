package dev.wafiul.kasa.parser.bank

import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.parser.model.NotificationPayload
import dev.wafiul.kasa.parser.model.ParseOutcome
import dev.wafiul.kasa.parser.support.FixtureRunner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BcaParserTest {
    private val parser = BcaParser()

    @Test
    fun `all bca fixtures pass`() {
        val count = FixtureRunner.runDirectory(parser, "fixtures/bca", minimumExpected = 14)
        assertEquals(14, count)
    }

    @Test
    fun `blank content returns NotTransaction`() {
        val outcome = parser.parse(
            NotificationPayload("com.bca", null, 1L, title = "  ", text = null)
        )
        assertEquals(ParseOutcome.NotTransaction("empty"), outcome)
    }

    @Test
    fun `masked rekening extracts accountHint without picking balance`() {
        val outcome = parser.parse(
            NotificationPayload(
                sourcePackage = "com.bca",
                notificationKey = "k",
                postedAt = 1L,
                text = "Debit rekening ****4321 sebesar Rp 88.000 di Merchant Maju. Saldo tersisa Rp 911.000"
            )
        )
        assertTrue(outcome is ParseOutcome.Success)
        val data = (outcome as ParseOutcome.Success).data
        assertEquals(88_000L, data.amount)
        assertEquals(Direction.OUT, data.direction)
        assertEquals("4321", data.accountHint)
    }

    @Test
    fun `explicit transfer cue wins over preceding balance amount`() {
        val outcome = parser.parse(
            NotificationPayload(
                sourcePackage = "com.bca",
                notificationKey = "k2",
                postedAt = 2L,
                text = "Saldo Rp 9.000.000. Transfer ke Budi sebesar Rp 75.000 berhasil"
            )
        )
        assertTrue(outcome is ParseOutcome.Success)
        val data = (outcome as ParseOutcome.Success).data
        assertEquals(75_000L, data.amount)
        assertEquals("Budi", data.counterparty)
    }

    @Test
    fun `zero nominal is rejected as amount_not_found`() {
        val outcome = parser.parse(
            NotificationPayload("com.bca", null, 1L, text = "Transfer ke Budi sebesar Rp 0 gagal")
        )
        assertTrue(outcome is ParseOutcome.Failed)
        assertEquals("amount_not_found", (outcome as ParseOutcome.Failed).reason)
    }
}
