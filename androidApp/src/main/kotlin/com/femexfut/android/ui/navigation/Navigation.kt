package com.femexfut.android.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import com.femexfut.android.ui.screens.*
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

sealed class Screen(val route: String, val title: String, val icon: ImageVector) {
    data object Dashboard : Screen("dashboard", "Inicio", Icons.Default.Home)
    data object Teams : Screen("teams", "Equipos", Icons.Default.Shield)
    data object Players : Screen("players", "Jugadores", Icons.Default.Person)
    data object Tournaments : Screen("tournaments", "Torneos", Icons.Default.EmojiEvents)
    data object Matches : Screen("matches", "Partidos", Icons.Default.SportsSoccer)
}

val bottomNavItems = listOf(
    Screen.Dashboard,
    Screen.Teams,
    Screen.Players,
    Screen.Tournaments,
    Screen.Matches
)

@Composable
fun BottomNavBar(navController: NavHostController) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    NavigationBar {
        bottomNavItems.forEach { screen ->
            NavigationBarItem(
                icon = { Icon(screen.icon, contentDescription = screen.title) },
                label = { Text(screen.title, style = MaterialTheme.typography.labelSmall) },
                selected = currentRoute == screen.route,
                onClick = {
                    navController.navigate(screen.route) {
                        popUpTo(Screen.Dashboard.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }
    }
}

@Composable
fun FemexFutNavHost(
    navController: NavHostController,
    tenantId: String,
    modifier: Modifier = Modifier
) {
    NavHost(navController = navController, startDestination = Screen.Dashboard.route, modifier = modifier) {
        composable(Screen.Dashboard.route) {
            DashboardScreen(viewModel = koinViewModel())
        }
        composable(Screen.Teams.route) {
            TeamsScreen(viewModel = koinViewModel { parametersOf(tenantId) })
        }
        composable(Screen.Players.route) {
            PlayersScreen(viewModel = koinViewModel { parametersOf(tenantId) })
        }
        composable(Screen.Tournaments.route) {
            TournamentsScreen(viewModel = koinViewModel { parametersOf(tenantId) })
        }
        composable(Screen.Matches.route) {
            MatchesScreen(viewModel = koinViewModel { parametersOf(tenantId) })
        }
    }
}
