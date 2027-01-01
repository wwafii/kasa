package dev.wafiul.kasa.data.local.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v1 -> v2: indeks pendukung retensi raw text dan unique guard untuk unparsed_logs.
 * Baris duplikat dengan sourceNotificationKey yang sama (jika ada dari v1) dibersihkan
 * dengan menyimpan baris tertua sebelum membuat unique index, sehingga migrasi tidak
 * pernah gagal pada database yang sudah berisi data.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_transactions_createdAt` ON `transactions` (`createdAt`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_unparsed_logs_postedAt` ON `unparsed_logs` (`postedAt`)"
        )
        db.execSQL(
            """DELETE FROM `unparsed_logs`
                WHERE `sourceNotificationKey` IS NOT NULL
                  AND `id` NOT IN (
                      SELECT MIN(`id`) FROM `unparsed_logs`
                      WHERE `sourceNotificationKey` IS NOT NULL
                      GROUP BY `sourceNotificationKey`
                  )"""
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_unparsed_logs_sourceNotificationKey` ON `unparsed_logs` (`sourceNotificationKey`)"
        )
    }
}
