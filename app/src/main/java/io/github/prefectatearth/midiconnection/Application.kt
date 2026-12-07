package io.github.prefectatearth.midiconnection

import android.app.Application
import android.os.Build
import dev.zacsweers.metro.createGraphFactory
import dev.zacsweers.metrox.android.MetroAppComponentProviders
import dev.zacsweers.metrox.android.MetroApplication
import io.github.prefectatearth.midiconnection.di.AppGraph
import timber.log.Timber

class Application :
    Application(),
    MetroApplication {
    override val appComponentProviders: MetroAppComponentProviders by lazy {
        createGraphFactory<AppGraph.Factory>().create(this)
    }

    override fun onCreate() {
        super.onCreate()
        Timber.plant(Timber.DebugTree())
        val runTimeInfo =
            """
            | 
            |------------ APP START ------------
            |* Android Device: ${Build.MANUFACTURER} ${Build.MODEL}
            |* Android ${Build.VERSION.RELEASE}
            |* App Version: 0.0.1 
            |-----------------------------------
            """.trimMargin()
        Timber.i(runTimeInfo)
    }
}
