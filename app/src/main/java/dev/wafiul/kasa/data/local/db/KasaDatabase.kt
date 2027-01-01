package dev.wafiul.kasa.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import dev.wafiul.kasa.data.local.dao.AccountDao
import dev.wafiul.kasa.data.local.dao.BudgetDao
import dev.wafiul.kasa.data.local.dao.CategoryDao
import dev.wafiul.kasa.data.local.dao.RuleDao
import dev.wafiul.kasa.data.local.dao.TransactionDao
import dev.wafiul.kasa.data.local.dao.UnparsedLogDao
import dev.wafiul.kasa.data.local.entity.AccountEntity
import dev.wafiul.kasa.data.local.entity.BudgetEntity
import dev.wafiul.kasa.data.local.entity.CategoryEntity
import dev.wafiul.kasa.data.local.entity.RuleEntity
import dev.wafiul.kasa.data.local.entity.TransactionEntity
import dev.wafiul.kasa.data.local.entity.UnparsedLogEntity

@Database(
    entities = [
        AccountEntity::class,
        BudgetEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        RuleEntity::class,
        UnparsedLogEntity::class
    ],
    version = 3,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class KasaDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun ruleDao(): RuleDao
    abstract fun unparsedLogDao(): UnparsedLogDao
    abstract fun budgetDao(): BudgetDao
}
