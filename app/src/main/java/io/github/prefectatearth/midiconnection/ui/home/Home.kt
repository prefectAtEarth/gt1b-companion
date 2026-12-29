package io.github.prefectatearth.midiconnection.ui.home

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import io.github.prefectatearth.midiconnection.R
import io.github.prefectatearth.midiconnection.gt1b.protocol.PatchNumber
import io.github.prefectatearth.midiconnection.gt1b.protocol.Preset
import io.github.prefectatearth.midiconnection.routes.HomeRoute.NavTrigger
import io.github.prefectatearth.midiconnection.ui.DeviceUiState
import io.github.prefectatearth.midiconnection.ui.UsbDeviceViewModel
import io.github.prefectatearth.midiconnection.ui.theme.MidiConnectionTheme

@Suppress("UnusedParameter") // no navigation from here yet
@Composable
fun Home(
    viewModel: UsbDeviceViewModel = metroViewModel(),
    navTrigger: (NavTrigger) -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HomeScreen(
        state = state,
        onGrantAccess = { viewModel.requestAccess(context) },
        onRetry = { viewModel.retry(context) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: DeviceUiState,
    onGrantAccess: () -> Unit,
    onRetry: () -> Unit,
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.top_bar_title)) }) },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (state) {
                is DeviceUiState.Connected -> {
                    PresetCard(state.preset)
                }

                DeviceUiState.NoDevice -> {
                    Icon(
                        painter = painterResource(R.drawable.ic_usb),
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                    )
                    Message(R.string.state_no_device)
                }

                DeviceUiState.PermissionDenied -> {
                    Message(R.string.state_permission_denied)
                    Button(onClick = onGrantAccess) { Text(stringResource(R.string.action_grant_access)) }
                }

                DeviceUiState.Reading -> {
                    CircularProgressIndicator()
                    Message(R.string.state_reading)
                }

                is DeviceUiState.Error -> {
                    Message(R.string.state_error)
                    FilledTonalButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
                }
            }
        }
    }
}

@Composable
private fun PresetCard(preset: Preset) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(24.dp)) {
            Text(text = preset.number.label, style = MaterialTheme.typography.displayLarge)
            Text(
                text = preset.name.ifEmpty { stringResource(R.string.preset_no_name) },
                style = MaterialTheme.typography.headlineMedium,
            )
        }
    }
}

@Composable
private fun Message(
    @StringRes text: Int,
) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun PreviewState(state: DeviceUiState) {
    MidiConnectionTheme {
        HomeScreen(state = state, onGrantAccess = {}, onRetry = {})
    }
}

@Preview
@Composable
private fun ConnectedPreview() = PreviewState(DeviceUiState.Connected(Preset(PatchNumber(6), "Funky Slap")))

@Preview
@Composable
private fun NoDevicePreview() = PreviewState(DeviceUiState.NoDevice)

@Preview
@Composable
private fun PermissionDeniedPreview() = PreviewState(DeviceUiState.PermissionDenied)

@Preview
@Composable
private fun ReadingPreview() = PreviewState(DeviceUiState.Reading)

@Preview
@Composable
private fun ErrorPreview() = PreviewState(DeviceUiState.Error("timeout"))
