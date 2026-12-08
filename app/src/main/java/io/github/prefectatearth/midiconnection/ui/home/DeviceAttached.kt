package io.github.prefectatearth.midiconnection.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.prefectatearth.midiconnection.routes.DeviceAttachedRoute.NavTrigger
import io.github.prefectatearth.midiconnection.ui.theme.MidiConnectionTheme

@Composable
fun DeviceAttached(navTrigger: (NavTrigger) -> Unit) {
    DeviceAttachedScreen(navTrigger)
}

@Composable
fun DeviceAttachedScreen(navTrigger: (NavTrigger) -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        Text(text = "Device attached")
        Spacer(modifier = Modifier.size(32.dp))
        HorizontalDivider()
    }
}

@Preview
@Composable
fun DeviceAttachedPreview() {
    MidiConnectionTheme {
        DeviceAttachedScreen {}
    }
}
