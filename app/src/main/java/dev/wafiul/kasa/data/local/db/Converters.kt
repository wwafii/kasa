package dev.wafiul.kasa.data.local.db

import androidx.room.TypeConverter
import dev.wafiul.kasa.domain.model.AccountType
import dev.wafiul.kasa.domain.model.Direction
import dev.wafiul.kasa.domain.model.TransactionStatus
import dev.wafiul.kasa.domain.model.TransactionType

class Converters {
    @TypeConverter
    fun fromTransactionType(value: TransactionType?): String? = value?.name

    @TypeConverter
    fun toTransactionType(value: String?): TransactionType? =
        value?.let { raw -> TransactionType.entries.firstOrNull { it.name == raw } }

    @TypeConverter
    fun fromTransactionStatus(value: TransactionStatus?): String? = value?.name

    @TypeConverter
    fun toTransactionStatus(value: String?): TransactionStatus? =
        value?.let { raw -> TransactionStatus.entries.firstOrNull { it.name == raw } }

    @TypeConverter
    fun fromDirection(value: Direction?): String? = value?.name

    @TypeConverter
    fun toDirection(value: String?): Direction? =
        value?.let { raw -> Direction.entries.firstOrNull { it.name == raw } }

    @TypeConverter
    fun fromAccountType(value: AccountType?): String? = value?.name

    @TypeConverter
    fun toAccountType(value: String?): AccountType? =
        value?.let { raw -> AccountType.entries.firstOrNull { it.name == raw } }
}
