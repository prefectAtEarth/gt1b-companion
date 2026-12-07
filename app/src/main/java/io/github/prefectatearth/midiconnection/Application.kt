package io.github.prefectatearth.midiconnection

import android.app.Application
import android.os.Build
import android.util.Log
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
        val tree =
            if (BuildConfig.DEBUG) {
                Timber.DebugTree()
            } else {
                CrashReporter()
            }
        Timber.plant(tree)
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

    private class CrashReporter : Timber.Tree() {
        override fun log(
            priority: Int,
            tag: String?,
            message: String,
            t: Throwable?,
        ) {
            // drop ASSERT, DEBUG, INFO and VERBOSE messages
            if (priority in listOf(Log.ERROR, Log.WARN)) {
                Log.println(priority, tag, message)
            }
        }
    }
}
