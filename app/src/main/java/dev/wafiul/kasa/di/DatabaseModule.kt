package dev.wafiul.kasa.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.wafiul.kasa.data.local.db.KasaDatabase
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideKasaDatabase(@ApplicationContext context: Context): KasaDatabase =
        Room.databaseBuilder(context, KasaDatabase::class.java, "kasa.db").build()
}
