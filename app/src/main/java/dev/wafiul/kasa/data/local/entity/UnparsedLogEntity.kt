package dev.wafiul.kasa.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "unparsed_logs",
    indices = [
        Index("sourcePackage", "postedAt"),
        Index("postedAt"),
        Index(value = ["sourceNotificationKey"], unique = true)
    ]
)
data class UnparsedLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourcePackage: String,
    val sourceNotificationKey: String? = null,
    val postedAt: Long,
    val rawText: String?,
    val reason: String,
    val payloadHash: String? = null,
    val isResolved: Boolean = false
)
