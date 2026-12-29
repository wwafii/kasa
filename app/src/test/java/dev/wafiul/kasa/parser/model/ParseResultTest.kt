package dev.wafiul.kasa.parser.model

import dev.wafiul.kasa.domain.model.Direction
import org.junit.Test

class ParseResultTest {

    @Test(expected = IllegalArgumentException::class)
    fun `amount zero is rejected`() {
        ParseResult(amount = 0L, direction = Direction.IN, parserKey = "test", rawText = "x")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `negative amount is rejected`() {
        ParseResult(amount = -50L, direction = Direction.OUT, parserKey = "test", rawText = "x")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `negative feeAmount is rejected`() {
        ParseResult(amount = 1000L, direction = Direction.OUT, feeAmount = -1L, parserKey = "test", rawText = "x")
    }
}
