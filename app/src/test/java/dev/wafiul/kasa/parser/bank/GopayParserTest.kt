package dev.wafiul.kasa.parser.bank

import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.parser.model.NotificationPayload
import dev.wafiul.kasa.parser.model.ParseOutcome
import dev.wafiul.kasa.parser.support.FixtureRunner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GopayParserTest {
    private val parser = GopayParser()

    @Test
    fun `all gopay fixtures pass`() {
        val count = FixtureRunner.runDirectory(parser, "fixtures/gopay", minimumExpected = 12)
        assertEquals(12, count)
    }

    @Test
    fun `fee mentioned first does not override main transfer amount`() {
        val outcome = parser.parse(
            NotificationPayload(
                "com.gojek.gopay", null, 1L,
                text = "Biaya admin Rp 2.500, total transfer ke Doni Rp 102.500 berhasil"
            )
        )
        assertTrue("Unexpected outcome: $outcome", outcome is ParseOutcome.Success)
        val data = (outcome as ParseOutcome.Success).data
        assertEquals(102_500L, data.amount)
        assertEquals(2_500L, data.feeAmount)
        assertEquals(Direction.OUT, data.direction)
    }
}
