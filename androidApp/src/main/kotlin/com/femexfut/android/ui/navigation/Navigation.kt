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

// TODO: replace with real tenantId from auth state once LoginScreen wires AuthViewModel.
// For now we use the seed league UUID so Tournaments/Matches screens can instantiate
// their ViewModels via Koin without crashing at startup.
private const val PLACEHOLDER_TENANT_ID = "00000000-0000-0000-0000-000000000001"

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
fun FemexFutNavHost(navController: NavHostController, modifier: Modifier = Modifier) {
    NavHost(navController = navController, startDestination = Screen.Dashboard.route, modifier = modifier) {
        composable(Screen.Dashboard.route) { DashboardScreen() }
        composable(Screen.Teams.route) { TeamsScreen() }
        composable(Screen.Players.route) { PlayersScreen() }
        composable(Screen.Tournaments.route) {
            TournamentsScreen(viewModel = koinViewModel { parametersOf(PLACEHOLDER_TENANT_ID) })
        }
        composable(Screen.Matches.route) {
            MatchesScreen(viewModel = koinViewModel { parametersOf(PLACEHOLDER_TENANT_ID) })
        }
    }
}
