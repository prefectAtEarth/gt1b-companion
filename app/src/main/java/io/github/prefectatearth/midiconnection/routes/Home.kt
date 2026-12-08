@file:Suppress("MatchingDeclarationName", "ktlint:standard:filename")

package io.github.prefectatearth.midiconnection.routes

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
object HomeRoute : NavKey {
    sealed class NavTrigger {
        data class ShowError(
            val error: ErrorRoute,
        ) : NavTrigger()
    }
}

@Serializable
object DeviceAttachedRoute : NavKey {
    sealed class NavTrigger {
        data class ShowError(
            val error: ErrorRoute,
        ) : NavTrigger()
    }
}
