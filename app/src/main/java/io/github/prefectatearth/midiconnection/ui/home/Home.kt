package io.github.prefectatearth.midiconnection.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.prefectatearth.midiconnection.R
import io.github.prefectatearth.midiconnection.routes.HomeRoute.NavTrigger
import io.github.prefectatearth.midiconnection.ui.theme.MidiConnectionTheme

@Composable
fun Home(navTrigger: (NavTrigger) -> Unit) {
    HomeScreen(navTrigger)
}

@Composable
fun HomeScreen(navTrigger: (NavTrigger) -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        Text(text = "Welcome to ${stringResource(R.string.app_name)}")
        Spacer(modifier = Modifier.size(32.dp))
        HorizontalDivider()
    }
}

@Preview
@Composable
fun HomePreview() {
    MidiConnectionTheme {
        HomeScreen {}
    }
}
