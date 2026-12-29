package dev.wafiul.kasa.parser

class ParserRegistry(parsers: Set<@JvmSuppressWildcards BankNotificationParser>) {
    private val byPackage: Map<String, BankNotificationParser> = buildMap {
        parsers.forEach { parser ->
            parser.supportedPackages.forEach { pkg ->
                require(!containsKey(pkg)) { "Duplicate parser registered for package '$pkg'" }
                put(pkg, parser)
            }
        }
    }

    val supportedPackages: Set<String>
        get() = byPackage.keys

    fun find(packageName: String): BankNotificationParser? = byPackage[packageName]
}
