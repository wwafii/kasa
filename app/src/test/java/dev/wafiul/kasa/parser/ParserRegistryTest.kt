package dev.wafiul.kasa.parser

import dev.wafiul.kasa.parser.bank.BcaParser
import dev.wafiul.kasa.parser.bank.GopayParser
import dev.wafiul.kasa.parser.model.NotificationPayload
import dev.wafiul.kasa.parser.model.ParseOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ParserRegistryTest {

    private val bca = BcaParser()
    private val gopay = GopayParser()

    @Test
    fun `routes all supported BCA and GoPay packages to correct parser`() {
        val registry = ParserRegistry(setOf(bca, gopay))

        assertSame(bca, registry.find("com.bca"))
        assertSame(bca, registry.find("com.bca.mybca.omni.android"))
        assertSame(gopay, registry.find("com.gojek.gopay"))
        assertSame(gopay, registry.find("com.gojek.app"))

        assertEquals(
            setOf("com.bca", "com.bca.mybca.omni.android", "com.gojek.gopay", "com.gojek.app"),
            registry.supportedPackages
        )
    }

    @Test
    fun `returns null for unregistered package including self package`() {
        val registry = ParserRegistry(setOf(bca, gopay))
        assertNull(registry.find("dev.wafiul.kasa"))
        assertNull(registry.find("com.whatsapp"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects two parsers claiming the same package`() {
        val conflicting = object : BankNotificationParser {
            override val packageName = "com.bca"
            override val parserKey = "conflict"
            override fun parse(payload: NotificationPayload): ParseOutcome = ParseOutcome.NotTransaction("stub")
        }
        ParserRegistry(setOf(bca, conflicting))
    }

    @Test
    fun `parser with only primary packageName works via default supportedPackages`() {
        val custom = object : BankNotificationParser {
            override val packageName = "com.example.bank"
            override val parserKey = "example"
            override fun parse(payload: NotificationPayload): ParseOutcome = ParseOutcome.NotTransaction("stub")
        }
        val registry = ParserRegistry(setOf(custom))
        assertTrue(registry.find("com.example.bank") === custom)
        assertNull(registry.find("com.example.other"))
    }
}
