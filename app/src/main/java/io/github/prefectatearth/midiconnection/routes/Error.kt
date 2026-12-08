package io.github.prefectatearth.midiconnection.routes

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.navigation3.runtime.NavKey
import io.github.prefectatearth.midiconnection.R
import kotlinx.serialization.Serializable

data class ErrorContent(
    val title: @Composable () -> String,
    val message: @Composable () -> String,
    val secondary: (@Composable () -> String)? = null,
    val primary: @Composable () -> String,
)

@Serializable
enum class ErrorRoute(
    val content: ErrorContent,
) : NavKey {
    DisplayEntryNotFound(
        content =
            ErrorContent(
                title = { stringResource(id = R.string.error_display_entry_not_found_title) },
                message = { stringResource(id = R.string.error_display_entry_not_found_message) },
                primary = { stringResource(id = R.string.error_display_entry_not_found_primary_button) },
            ),
    )
}
