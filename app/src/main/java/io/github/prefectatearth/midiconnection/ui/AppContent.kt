package io.github.prefectatearth.midiconnection.ui

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.util.Consumer
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import dev.zacsweers.metrox.viewmodel.metroViewModel
import io.github.prefectatearth.midiconnection.di.NavScope
import io.github.prefectatearth.midiconnection.routes.ErrorRoute
import io.github.prefectatearth.midiconnection.routes.HomeRoute
import io.github.prefectatearth.midiconnection.routes.navBarRoutes
import io.github.prefectatearth.midiconnection.ui.common.NavBar
import io.github.prefectatearth.midiconnection.ui.common.rememberSharedViewModelStoreNavEntryDecorator
import io.github.prefectatearth.midiconnection.ui.extensions.windowInsetsNavBar
import io.github.prefectatearth.midiconnection.ui.theme.MidiConnectionTheme
import timber.log.Timber

@Composable
fun AppContent(
    navScopes: Set<NavScope>,
    backStack: NavBackStack<NavKey> = rememberNavBackStack(HomeRoute),
    usbDeviceViewModel: UsbDeviceViewModel = metroViewModel(),
) {
    MidiConnectionTheme {
        val context = LocalContext.current.applicationContext
        val activity = LocalActivity.current as? ComponentActivity

        LifecycleStartEffect(usbDeviceViewModel) {
            usbDeviceViewModel.onStart(context)
            onStopOrDispose { usbDeviceViewModel.onStop(context) }
        }

        // The activity is singleTask: plugging the board in while it is in the foreground only delivers a new intent.
        DisposableEffect(activity, usbDeviceViewModel) {
            val listener = Consumer<Intent> { usbDeviceViewModel.onDeviceAttachedIntent(context, it) }
            activity?.addOnNewIntentListener(listener)
            onDispose { activity?.removeOnNewIntentListener(listener) }
        }

        val currentRouteHasNavBar = backStack.lastOrNull() in navBarRoutes
        Scaffold(
            //contentWindowInsets = WindowInsets(left = 0, top = 0, right = 0, bottom = 0),
            bottomBar = {
                if (currentRouteHasNavBar) {
                    NavBar(backStack) { navBarRoute, isSelected ->
                        if (!isSelected) {
                            if (backStack.lastOrNull() in navBarRoutes) backStack.removeLastOrNull()
                            backStack.add(navBarRoute)
                        }
                    }
                }
            },
        ) { innerPadding ->
            NavDisplay(
                backStack = backStack,
                modifier =
                    Modifier
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                        .windowInsetsNavBar(currentRouteHasNavBar),
                onBack = { backStack.removeLastOrNull() },
                entryDecorators =
                    listOf(
                        rememberSaveableStateHolderNavEntryDecorator(),
                        rememberViewModelStoreNavEntryDecorator(),
                        rememberSharedViewModelStoreNavEntryDecorator(),
                    ),
                entryProvider =
                    entryProvider(fallback = { key ->
                        NavEntry(key) {
                            LaunchedEffect(key) {
                                Timber.e("Unknown key: $key")
                                backStack.removeLastOrNull()
                                backStack.add(ErrorRoute.DisplayEntryNotFound)
                            }
                        }
                    }) {
                        navScopes.forEach { scope ->
                            scope(backStack)
                        }
                    },
            )
        }
    }
}
