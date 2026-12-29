package dev.wafiul.kasa.parser.model

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationPayloadTest {

    @Test
    fun `content prefers bigText over preview text without duplicating it`() {
        val payload = NotificationPayload(
            sourcePackage = "com.bca",
            notificationKey = "k1",
            postedAt = 1L,
            title = "BCA mobile",
            text = "Transfer berhasil Rp 50.000",
            bigText = "Transfer berhasil Rp 50.000 ke Budi",
            subText = "Saldo"
        )
        assertEquals("BCA mobile\nTransfer berhasil Rp 50.000 ke Budi\nSaldo", payload.content)
    }

    @Test
    fun `content keeps extra text info that is not inside bigText`() {
        val payload = NotificationPayload(
            sourcePackage = "com.bca",
            notificationKey = "k1",
            postedAt = 1L,
            title = null,
            text = "Sisa saldo Rp 900.000",
            bigText = "Transfer ke Budi Rp 50.000 berhasil",
            subText = null
        )
        assertEquals("Transfer ke Budi Rp 50.000 berhasil\nSisa saldo Rp 900.000", payload.content)
    }

    @Test
    fun `content omits blank fields and duplicates exact lines`() {
        val payload = NotificationPayload(
            sourcePackage = "com.bca",
            notificationKey = null,
            postedAt = 0L,
            title = "  GoPay  ",
            text = "",
            bigText = "   ",
            subText = "GoPay"
        )
        assertEquals("GoPay", payload.content)
    }

    @Test
    fun `copy recomputes content`() {
        val original = NotificationPayload(
            sourcePackage = "com.bca",
            notificationKey = null,
            postedAt = 0L,
            text = "Lama"
        )
        val updated = original.copy(text = "Baru Rp 10.000")
        assertEquals("Baru Rp 10.000", updated.content)
    }
}
