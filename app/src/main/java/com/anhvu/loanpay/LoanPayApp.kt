package com.anhvu.loanpay

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.anhvu.loanpay.data.outbox.OutboxDrainCoordinator
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * ARCH: the Application class stays almost empty on purpose — all object
 * graphs are declared in Hilt modules next to the code they wire. The two
 * things that DO live here are process-scoped by nature: WorkManager's
 * worker factory and the outbox drain triggers.
 * // VS-IOS: the iOS twin builds its composition root by hand in the App
 * struct; Hilt generates the equivalent wiring from annotations at compile
 * time, trading explicitness for compile-checked completeness.
 */
@HiltAndroidApp
class LoanPayApp :
    Application(),
    Configuration.Provider {
    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var outboxDrainCoordinator: OutboxDrainCoordinator

    // KOTLIN: WorkManager is initialized on demand with this configuration
    // (the default initializer is removed in the manifest) so @HiltWorker
    // workers can be constructor-injected.
    override val workManagerConfiguration: Configuration
        get() =
            Configuration
                .Builder()
                .setWorkerFactory(workerFactory)
                .build()

    override fun onCreate() {
        super.onCreate()
        outboxDrainCoordinator.start()
    }
}
