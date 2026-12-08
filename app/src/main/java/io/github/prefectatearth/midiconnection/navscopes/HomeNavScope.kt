package io.github.prefectatearth.midiconnection.navscopes

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.IntoSet
import dev.zacsweers.metro.Provides
import io.github.prefectatearth.midiconnection.di.NavScope
import io.github.prefectatearth.midiconnection.routes.DeviceAttachedRoute
import io.github.prefectatearth.midiconnection.routes.HomeRoute
import io.github.prefectatearth.midiconnection.ui.common.shareViewModel
import io.github.prefectatearth.midiconnection.ui.home.DeviceAttached
import io.github.prefectatearth.midiconnection.ui.home.Home

@ContributesTo(AppScope::class)
@BindingContainer
object HomeNavScope {
    @Provides
    @IntoSet
    fun provideNavScope(): NavScope =
        { backStack ->
            entry<HomeRoute>(metadata = shareViewModel()) {
                Home { navigationTrigger ->
                    when (navigationTrigger) {
                        is HomeRoute.NavTrigger.ShowError -> {
                            backStack.removeLastOrNull()
                            backStack.add(navigationTrigger.error)
                        }
                    }
                }
            }
            entry<DeviceAttachedRoute>(metadata = shareViewModel()) {
                DeviceAttached { navigationTrigger ->
                    when (navigationTrigger) {
                        is DeviceAttachedRoute.NavTrigger.ShowError -> TODO("Not yet implemented")
                    }
                }
            }
        }
}
