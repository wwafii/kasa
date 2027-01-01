package dev.wafiul.kasa.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.wafiul.kasa.data.local.dao.AccountDao
import dev.wafiul.kasa.data.local.dao.BudgetDao
import dev.wafiul.kasa.data.local.dao.CategoryDao
import dev.wafiul.kasa.data.local.dao.RuleDao
import dev.wafiul.kasa.data.local.dao.TransactionDao
import dev.wafiul.kasa.data.local.dao.UnparsedLogDao
import dev.wafiul.kasa.data.local.db.KasaDatabase
import dev.wafiul.kasa.data.local.db.MIGRATION_1_2
import dev.wafiul.kasa.data.local.db.MIGRATION_2_3
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideKasaDatabase(@ApplicationContext context: Context): KasaDatabase =
        Room.databaseBuilder(context, KasaDatabase::class.java, "kasa.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .build()

    @Provides
    fun provideAccountDao(db: KasaDatabase): AccountDao = db.accountDao()

    @Provides
    fun provideCategoryDao(db: KasaDatabase): CategoryDao = db.categoryDao()

    @Provides
    fun provideTransactionDao(db: KasaDatabase): TransactionDao = db.transactionDao()

    @Provides
    fun provideRuleDao(db: KasaDatabase): RuleDao = db.ruleDao()

    @Provides
    fun provideUnparsedLogDao(db: KasaDatabase): UnparsedLogDao = db.unparsedLogDao()

    @Provides
    fun provideBudgetDao(db: KasaDatabase): BudgetDao = db.budgetDao()
}
