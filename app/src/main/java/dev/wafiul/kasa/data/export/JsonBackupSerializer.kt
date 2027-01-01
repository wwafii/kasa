package dev.wafiul.kasa.data.export

import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

/**
 * Serialisasi/deserialisasi [BackupDto] ke/from JSON.
 *
 * Menggunakan `ignoreUnknownKeys = true` agar backup dari versi lama tetap dapat
 * dibaca (forward-compatible), dan `prettyPrint = true` agar file hasil export
 * mudah diperiksa manusia.
 */
class JsonBackupSerializer {

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    fun serialize(backup: BackupDto): String = json.encodeToString(backup)

    fun deserialize(data: String): BackupDto = json.decodeFromString(data)
}
