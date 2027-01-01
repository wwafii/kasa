package dev.wafiul.kasa.di

import android.content.Context
import androidx.work.WorkManager
import dagger.Binds
import dagger.Module
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.wafiul.kasa.data.local.datastore.UserPrefs
import dev.wafiul.kasa.work.RawTextPurgeStore
import dev.wafiul.kasa.work.RawTextPurger
import dev.wafiul.kasa.work.RoomRawTextPurgeStore
import java.time.Clock
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class WorkModule {

    @Binds
    @Singleton
    abstract fun bindRawTextPurgeStore(impl: RoomRawTextPurgeStore): RawTextPurgeStore

    companion object {
        @Provides
        @Singleton
        fun provideRawTextPurger(
            store: RawTextPurgeStore,
            userPrefs: UserPrefs,
            clock: Clock
        ): RawTextPurger = RawTextPurger(store, userPrefs.rawTextRetentionDays, clock)

        @Provides
        @Singleton
        fun provideWorkManager(@ApplicationContext context: Context): WorkManager =
            WorkManager.getInstance(context)
    }
}
