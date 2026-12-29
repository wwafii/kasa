package dev.wafiul.kasa.parser.support

import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.parser.BankNotificationParser
import dev.wafiul.kasa.parser.model.NotificationPayload
import dev.wafiul.kasa.parser.model.ParseOutcome
import java.io.File
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.Properties
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

object FixtureRunner {
    private const val BASE_POSTED_AT = 1_767_038_400_000L

    fun runDirectory(parser: BankNotificationParser, directory: String, minimumExpected: Int): Int {
        val classLoader = requireNotNull(javaClass.classLoader) { "Test classLoader is null" }
        val resourceUrl = requireNotNull(
            classLoader.getResource(directory)
        ) { "Fixture directory not found on classpath: $directory" }
        require(resourceUrl.protocol == "file") { "Expected file protocol for $directory, got $resourceUrl" }

        val files = File(resourceUrl.toURI())
            .listFiles { file -> file.isFile && file.extension == "properties" }
            .orEmpty()
            .sortedBy { it.name }

        assertTrue(
            "Expected at least $minimumExpected fixtures in $directory, found ${files.size}",
            files.size >= minimumExpected
        )

        files.forEach { file -> runFixture(parser, file.name, loadProperties(file)) }
        return files.size
    }

    private fun loadProperties(file: File): Properties {
        return file.inputStream().use { stream ->
            Properties().apply {
                InputStreamReader(stream, StandardCharsets.UTF_8).use { load(it) }
            }
        }
    }

    private fun runFixture(parser: BankNotificationParser, name: String, props: Properties) {
        val payload = NotificationPayload(
            sourcePackage = props.getProperty("package") ?: parser.packageName,
            notificationKey = "fixture|$name",
            postedAt = BASE_POSTED_AT,
            title = props.getProperty("title"),
            text = props.getProperty("text"),
            bigText = props.getProperty("bigText"),
            subText = props.getProperty("subText")
        )
        val outcome = parser.parse(payload)
        when (props.getProperty("outcome")) {
            "SUCCESS" -> {
                assertTrue("[$name] Expected Success but was $outcome", outcome is ParseOutcome.Success)
                val data = (outcome as ParseOutcome.Success).data
                assertEquals("[$name] amount", props.getProperty("amount").toLong(), data.amount)
                assertEquals("[$name] direction", Direction.valueOf(props.getProperty("direction")), data.direction)
                assertEquals("[$name] parserKey", parser.parserKey, data.parserKey)
                assertEquals("[$name] feeAmount", props.getProperty("feeAmount", "0").toLong(), data.feeAmount)
                assertNull("[$name] occurredAt should stay null (processor uses postedAt)", data.occurredAt)
                assertEquals("[$name] rawText", payload.content, data.rawText)
                props.getProperty("counterparty")?.let {
                    assertEquals("[$name] counterparty", it, data.counterparty)
                }
                props.getProperty("accountHint")?.let {
                    assertEquals("[$name] accountHint", it, data.accountHint)
                }
            }
            "NOT_TRANSACTION" -> {
                assertTrue("[$name] Expected NotTransaction but was $outcome", outcome is ParseOutcome.NotTransaction)
                val actualReason = (outcome as ParseOutcome.NotTransaction).reason
                assertEquals("[$name] reason", props.getProperty("reason"), actualReason)
            }
            "FAILED" -> {
                assertTrue("[$name] Expected Failed but was $outcome", outcome is ParseOutcome.Failed)
                val failed = outcome as ParseOutcome.Failed
                assertEquals("[$name] reason", props.getProperty("reason"), failed.reason)
                assertTrue("[$name] Failed.rawText must not be blank", failed.rawText.isNotBlank())
            }
            else -> throw AssertionError("[$name] Unknown outcome '${props.getProperty("outcome")}'")
        }
        assertNotNull(outcome)
    }
}
