package dev.wafiul.kasa.work

import dev.wafiul.kasa.data.local.db.KasaDatabase
import javax.inject.Inject
import javax.inject.Singleton

/** Abstraksi kecil agar logika retensi dapat di-unit-test tanpa Android framework. */
interface RawTextPurgeStore {
    suspend fun purgeTransactionRawText(cutoff: Long, now: Long): Int
    suspend fun purgeUnparsedRawText(cutoff: Long): Int
}

@Singleton
class RoomRawTextPurgeStore @Inject constructor(
    private val db: KasaDatabase
) : RawTextPurgeStore {
    override suspend fun purgeTransactionRawText(cutoff: Long, now: Long): Int =
        db.transactionDao().purgeRawNotificationTextBefore(cutoff, now)

    override suspend fun purgeUnparsedRawText(cutoff: Long): Int =
        db.unparsedLogDao().purgeRawTextBefore(cutoff)
}
