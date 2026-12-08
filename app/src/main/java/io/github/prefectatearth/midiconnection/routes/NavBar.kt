@file:Suppress("MatchingDeclarationName", "ktlint:standard:filename")

package io.github.prefectatearth.midiconnection.routes

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
sealed interface NavBarRoute : NavKey {
    val label: Int
    val iconSelected: Int
    val iconUnselected: Int
}

val navBarRoutes: List<NavBarRoute> = listOf()
