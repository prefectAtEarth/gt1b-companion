package io.github.prefectatearth.midiconnection.ui.extensions

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed

fun Modifier.windowInsetsNavBar(consume: Boolean): Modifier =
    composed {
        if (consume) {
            this.consumeWindowInsets(WindowInsets.hardwareComponents.only(WindowInsetsSides.Bottom))
        } else {
            this
        }
    }

val WindowInsets.Companion.hardwareComponents: WindowInsets
    @Composable get() = systemBars.union(displayCutout)
