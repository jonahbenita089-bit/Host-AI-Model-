package com.example.hostaimodel.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp

sealed class Screen(val route: String, val title: String, val navLabel: String, val icon: ImageVector) {
    data object Home : Screen("home", "Home", "Home", Icons.Default.Home)
    data object Project : Screen("project", "Project", "Project", Icons.Default.Folder)
    data object Hosted : Screen("hosted", "Hosted", "Hosted", Icons.Default.RocketLaunch)
    data object Feed : Screen("feed", "Feed", "Feed", Icons.Default.Public)
    data object MyModels : Screen("mymodels", "My AI Model", "Models", Icons.Default.SmartToy)
    data object Me : Screen("me", "Me", "Me", Icons.Default.Person)
}

@Composable
fun BottomNavigationBar(
    currentRoute: String,
    isImmersiveFeed: Boolean = false,
    onNavigate: (String) -> Unit
) {
    val items = listOf(
        Screen.Home,
        Screen.Project,
        Screen.Hosted,
        Screen.Feed,
        Screen.MyModels,
        Screen.Me
    )

    NavigationBar(
        containerColor = if (isImmersiveFeed) Color.Black.copy(alpha = 0.86f) else MaterialTheme.colorScheme.surfaceContainer,
        contentColor = if (isImmersiveFeed) Color.White else MaterialTheme.colorScheme.onSurface
    ) {
        items.forEach { screen ->
            val isSelected = currentRoute == screen.route ||
                (screen == Screen.Feed && currentRoute.startsWith(Screen.Feed.route))
            NavigationBarItem(
                modifier = Modifier.testTag("nav_${screen.route}"),
                icon = { Icon(screen.icon, contentDescription = screen.title) },
                label = {
                    Text(
                        text = screen.navLabel,
                        fontSize = 10.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                selected = isSelected,
                colors = if (isImmersiveFeed) {
                    NavigationBarItemDefaults.colors(
                        selectedIconColor = Color.White,
                        selectedTextColor = Color.White,
                        indicatorColor = Color.White.copy(alpha = 0.16f),
                        unselectedIconColor = Color.White.copy(alpha = 0.62f),
                        unselectedTextColor = Color.White.copy(alpha = 0.62f)
                    )
                } else {
                    NavigationBarItemDefaults.colors()
                },
                onClick = {
                    if (!isSelected) {
                        onNavigate(screen.route)
                    }
                }
            )
        }
    }
}
