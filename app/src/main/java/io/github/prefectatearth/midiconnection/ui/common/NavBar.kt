package io.github.prefectatearth.midiconnection.ui.common

import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemColors
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation3.runtime.NavKey
import io.github.prefectatearth.midiconnection.routes.NavBarRoute
import io.github.prefectatearth.midiconnection.routes.navBarRoutes

@Composable
fun NavBar(
    backStack: List<NavKey>,
    onClick: (navBarRoute: NavBarRoute, isSelected: Boolean) -> Unit,
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        navBarRoutes.forEach { navBarRoute ->
            val isSelected = navBarRoute == backStack.last()
            NavigationBarItem(
                colors =
                    NavigationBarItemColors(
                        selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        selectedIndicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        disabledIconColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        disabledTextColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    ),
                selected = isSelected,
                onClick = {
                    onClick(navBarRoute, isSelected)
                },
                label = {
                    Text(stringResource(navBarRoute.label))
                },
                icon = {
                    Icon(
                        painter =
                            painterResource(
                                if (isSelected) navBarRoute.iconSelected else navBarRoute.iconUnselected,
                            ),
                        contentDescription = null,
                    )
                },
            )
        }
    }
}
