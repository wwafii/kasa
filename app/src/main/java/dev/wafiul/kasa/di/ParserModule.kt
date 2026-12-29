package dev.wafiul.kasa.di

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import dev.wafiul.kasa.parser.BankNotificationParser
import dev.wafiul.kasa.parser.ParserRegistry
import dev.wafiul.kasa.parser.bank.BcaParser
import dev.wafiul.kasa.parser.bank.GopayParser
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ParserModule {

    @Binds
    @IntoSet
    abstract fun bindBcaParser(impl: BcaParser): BankNotificationParser

    @Binds
    @IntoSet
    abstract fun bindGopayParser(impl: GopayParser): BankNotificationParser

    companion object {
        @Provides
        @Singleton
        fun provideParserRegistry(
            parsers: Set<@JvmSuppressWildcards BankNotificationParser>
        ): ParserRegistry = ParserRegistry(parsers)
    }
}
