-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keep class dev.wafiul.kasa.domain.model.** { *; }
-keep class dev.wafiul.kasa.data.export.** { *; }

# Hilt (Dagger) - generated code & reflection
-keep class dagger.hilt.** { *; }
-keep class javax.inject.* { *; }
-keep class dagger.internal.** { *; }
-keep @dagger.hilt.android.qualifiers.ApplicationContext class * { *; }
-keep @javax.inject.Inject class * { *; }

# Room - KSP-generated DAO & database implementation
-keep class dev.wafiul.kasa.data.local.db.KasaDatabase_* { *; }
-keep class dev.wafiul.kasa.data.local.dao.*_* { *; }
-keep class androidx.room.** { *; }
-keep class androidx.sqlite.db.** { *; }

# WorkManager + Hilt Worker
-keep class androidx.work.** { *; }
-keep class androidx.hilt.work.** { *; }
-keepnames class * extends androidx.work.Worker { *; }
-keepnames class * implements androidx.work.ProviderFactory { *; }
-keep class androidx.hilt.work.HiltWorkerFactory { *; }

# DataStore
-keep class androidx.datastore.** { *; }

# Kotlin coroutines reflection
-keep class kotlinx.coroutines.** { *; }
