package dev.wafiul.kasa

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import dev.wafiul.kasa.work.KasaWorkScheduler
import dev.wafiul.kasa.work.RawTextPurger
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@HiltAndroidApp
class KasaApp : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var workScheduler: KasaWorkScheduler
    @Inject lateinit var rawTextPurger: RawTextPurger

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        // WorkManager scheduling (Hilt-injected fields are ready at this point via @HiltAndroidApp)
        workScheduler.schedule()
        // C2: pembersihan raw text saat aplikasi dibuka, tidak menunggu WorkManager trigger
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                rawTextPurger.purge()
            } catch (e: Exception) {
                // Purge gagal tidak boleh mengganggu startup aplikasi
            }
        }
    }
}
