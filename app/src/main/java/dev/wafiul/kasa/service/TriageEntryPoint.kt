package dev.wafiul.kasa.service

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.wafiul.kasa.data.repository.TriageRepository

@EntryPoint
@InstallIn(SingletonComponent::class)
interface TriageEntryPoint {
    fun triageRepository(): TriageRepository

    fun triageNotifier(): TriageNotifier
}
