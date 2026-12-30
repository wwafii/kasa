package dev.wafiul.kasa.di

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.wafiul.kasa.data.repository.RoomEngineStore
import dev.wafiul.kasa.data.repository.RoomTriageStore
import dev.wafiul.kasa.data.repository.TriageStore
import dev.wafiul.kasa.engine.EngineStore
import java.time.Clock
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class EngineModule {

    @Binds
    @Singleton
    abstract fun bindEngineStore(impl: RoomEngineStore): EngineStore

    @Binds
    @Singleton
    abstract fun bindTriageStore(impl: RoomTriageStore): TriageStore

    companion object {
        @Provides
        @Singleton
        fun provideClock(): Clock = Clock.systemUTC()
    }
}
