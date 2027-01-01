package dev.wafiul.kasa.data.local.db

import dev.wafiul.kasa.domain.model.AccountType
import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConvertersTest {
    private val converters = Converters()

    @Test
    fun `transaction type round trip`() {
        TransactionType.entries.forEach {
            assertEquals(it, converters.toTransactionType(converters.fromTransactionType(it)))
        }
        assertNull(converters.toTransactionType(null))
    }

    @Test
    fun `transaction status round trip`() {
        TransactionStatus.entries.forEach {
            assertEquals(it, converters.toTransactionStatus(converters.fromTransactionStatus(it)))
        }
        assertNull(converters.toTransactionStatus(null))
    }

    @Test
    fun `direction round trip`() {
        Direction.entries.forEach {
            assertEquals(it, converters.toDirection(converters.fromDirection(it)))
        }
        assertNull(converters.toDirection(null))
    }

    @Test
    fun `account type round trip`() {
        AccountType.entries.forEach {
            assertEquals(it, converters.toAccountType(converters.fromAccountType(it)))
        }
        assertNull(converters.toAccountType(null))
    }

    @Test
    fun unknown_enum_values_return_null_instead_of_throwing() {
        assertNull(converters.toTransactionType("UNKNOWN"))
        assertNull(converters.toTransactionStatus("UNKNOWN"))
        assertNull(converters.toDirection("UNKNOWN"))
        assertNull(converters.toAccountType("UNKNOWN"))
    }
}
