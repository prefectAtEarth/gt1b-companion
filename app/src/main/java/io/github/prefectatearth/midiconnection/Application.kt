package io.github.prefectatearth.midiconnection

import android.app.Application
import android.os.Build
import android.util.Log
import dev.zacsweers.metro.createGraphFactory
import dev.zacsweers.metrox.android.MetroAppComponentProviders
import dev.zacsweers.metrox.android.MetroApplication
import io.github.prefectatearth.midiconnection.di.AppGraph

class Application :
    Application(),
    MetroApplication {
    override val appComponentProviders: MetroAppComponentProviders by lazy {
        createGraphFactory<AppGraph.Factory>().create(this)
    }

    override fun onCreate() {
        super.onCreate()
        val runTimeInfo =
            """
            | 
            |------------ APP START ------------
            |* Android Device: ${Build.MANUFACTURER} ${Build.MODEL}
            |* Android ${Build.VERSION.RELEASE}
            |* App Version: 0.0.1 
            |-----------------------------------
            """.trimMargin()
        Log.i("Application", runTimeInfo)
    }
}
