package dev.wafiul.kasa.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.wafiul.kasa.data.export.JsonBackupSerializer
import dev.wafiul.kasa.data.repository.AndroidSettingsRepository
import dev.wafiul.kasa.data.repository.RoomAccountRepository
import dev.wafiul.kasa.data.repository.RoomBackupRepository
import dev.wafiul.kasa.data.repository.RoomBudgetRepository
import dev.wafiul.kasa.data.repository.RoomCategoryRepository
import dev.wafiul.kasa.data.repository.RoomHealthRepository
import dev.wafiul.kasa.data.repository.RoomTransactionRepository
import dev.wafiul.kasa.domain.repository.AccountRepository
import dev.wafiul.kasa.domain.repository.BackupRepository
import dev.wafiul.kasa.domain.repository.BudgetRepository
import dev.wafiul.kasa.domain.repository.CategoryRepository
import dev.wafiul.kasa.domain.repository.HealthRepository
import dev.wafiul.kasa.domain.repository.SettingsRepository
import dev.wafiul.kasa.domain.repository.TransactionRepository
import dagger.Provides
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindTransactionRepository(impl: RoomTransactionRepository): TransactionRepository

    @Binds
    @Singleton
    abstract fun bindAccountRepository(impl: RoomAccountRepository): AccountRepository

    @Binds
    @Singleton
    abstract fun bindCategoryRepository(impl: RoomCategoryRepository): CategoryRepository

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: AndroidSettingsRepository): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindBudgetRepository(impl: RoomBudgetRepository): BudgetRepository

    @Binds
    @Singleton
    abstract fun bindBackupRepository(impl: RoomBackupRepository): BackupRepository

    @Binds
    @Singleton
    abstract fun bindHealthRepository(impl: RoomHealthRepository): HealthRepository

    companion object {
        @Provides
        @Singleton
        fun provideJsonBackupSerializer(): JsonBackupSerializer = JsonBackupSerializer()
    }
}
