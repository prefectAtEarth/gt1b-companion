package io.github.prefectatearth.midiconnection.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavEntryDecorator

@Composable
fun <T : Any> rememberSharedViewModelStoreNavEntryDecorator(
    viewModelStoreOwner: ViewModelStoreOwner =
        checkNotNull(LocalViewModelStoreOwner.current) {
            "No ViewModelStoreOwner provided by LocalViewModelStoreOwner"
        },
) = remember { SharedViewModelStoreNavEntryDecorator<T>(viewModelStoreOwner) }

class SharedViewModelStoreNavEntryDecorator<T : Any>(
    viewModelStoreOwner: ViewModelStoreOwner,
) : NavEntryDecorator<T>(
    decorate = { entry ->
        if (entry.shareViewModel) {
            CompositionLocalProvider(LocalViewModelStoreOwner provides viewModelStoreOwner) {
                entry.Content()
            }
        } else {
            entry.Content()
        }
    },
    onPop = { },
)

private const val SHARE_VIEW_MODEL_SPEC = "shareViewModelSpec"

fun shareViewModel() = mapOf(SHARE_VIEW_MODEL_SPEC to true)

val NavEntry<*>.shareViewModel: Boolean
    get() = metadata[SHARE_VIEW_MODEL_SPEC] as? Boolean ?: false
