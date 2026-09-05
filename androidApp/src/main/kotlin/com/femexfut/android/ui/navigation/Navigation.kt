package com.femexfut.android.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.femexfut.android.ui.screens.*
import com.femexfut.android.ui.viewmodel.AuthViewModel
import com.femexfut.android.ui.viewmodel.MatchLineupViewModel
import com.femexfut.android.ui.viewmodel.PlayerSuspensionViewModel
import com.femexfut.android.ui.viewmodel.RefereeSheetViewModel
import com.femexfut.android.ui.viewmodel.TeamStaffViewModel
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

sealed class Screen(val route: String, val title: String, val icon: ImageVector) {
    data object Dashboard : Screen("dashboard", "Inicio", Icons.Default.Home)
    data object Teams : Screen("teams", "Equipos", Icons.Default.Shield)
    data object MyTeams : Screen("teams", "Mis Equipos", Icons.Default.Shield)
    data object Players : Screen("players", "Jugadores", Icons.Default.Person)
    data object Tournaments : Screen("tournaments", "Torneos", Icons.Default.EmojiEvents)
    data object Matches : Screen("matches", "Partidos", Icons.Default.SportsSoccer)
    data object MyMatches : Screen("matches", "Mis Partidos", Icons.Default.SportsSoccer)
    data object Standings : Screen("standings", "Posiciones", Icons.Default.BarChart)
    data object Users : Screen("users", "Usuarios", Icons.Default.ManageAccounts)
    data object Suspensions : Screen("suspensions", "Sanciones", Icons.Default.Block)
    data object Organizations : Screen("organizations", "Organizaciones", Icons.Default.Business)
    data object Profile : Screen("profile", "Mi perfil", Icons.Default.AccountCircle)
}

private val ADMIN_ROLES = setOf("ADMIN_L1", "ADMIN_L2", "SUPER_ADMIN")

/**
 * Navigation items por rol. Para SUPER_ADMIN distinguimos entre el modo
 * "puro" (sólo Organizaciones) y el modo impersonando (admin nav + Organizaciones
 * para poder volver).
 */
fun navItemsForRole(userRole: String?, isImpersonating: Boolean = false): List<Screen> = when {
    // SUPER_ADMIN puro: gestiona organizaciones + su propio perfil.
    userRole == "SUPER_ADMIN" && !isImpersonating -> listOf(Screen.Organizations, Screen.Profile)
    userRole == "SUPER_ADMIN" && isImpersonating -> listOf(
        Screen.Dashboard, Screen.Teams, Screen.Players, Screen.Tournaments,
        Screen.Matches, Screen.Standings, Screen.Users, Screen.Suspensions, Screen.Organizations, Screen.Profile
    )
    userRole == "DT" -> listOf(Screen.MyTeams, Screen.Players, Screen.MyMatches, Screen.Standings, Screen.Profile)
    userRole == "ARBITRO" -> listOf(Screen.Matches, Screen.Standings, Screen.Profile)
    userRole == "VISOR" -> listOf(Screen.Tournaments, Screen.Matches, Screen.Standings, Screen.Profile)
    userRole in ADMIN_ROLES -> listOf(
        Screen.Dashboard, Screen.Teams, Screen.Players, Screen.Tournaments,
        Screen.Matches, Screen.Standings, Screen.Users, Screen.Suspensions, Screen.Profile
    )
    else -> listOf(
        Screen.Dashboard, Screen.Teams, Screen.Players, Screen.Tournaments,
        Screen.Matches, Screen.Standings, Screen.Users, Screen.Suspensions, Screen.Profile
    )
}

fun startDestinationForRole(userRole: String?, isImpersonating: Boolean = false): String = when {
    userRole == "SUPER_ADMIN" && !isImpersonating -> Screen.Organizations.route
    userRole == "DT" -> Screen.Teams.route
    userRole == "ARBITRO" -> Screen.Matches.route
    userRole == "VISOR" -> Screen.Tournaments.route
    else -> Screen.Dashboard.route
}

@Composable
fun FemexFutNavHost(
    navController: NavHostController,
    ownerL1Id: String,
    userRole: String?,
    currentUserId: String?,
    userName: String?,
    userEmail: String?,
    isImpersonating: Boolean,
    authViewModel: AuthViewModel,
    onImpersonationStarted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val startRoute = startDestinationForRole(userRole, isImpersonating)
    NavHost(navController = navController, startDestination = startRoute, modifier = modifier) {
        composable(Screen.Dashboard.route) {
            DashboardScreen(viewModel = koinViewModel())
        }
        composable(Screen.Teams.route) {
            TeamsScreen(
                viewModel = koinViewModel { parametersOf(ownerL1Id) },
                userRole = userRole,
                currentUserId = currentUserId,
                onOpenTeam = { teamId, teamName, isDt ->
                    // teamName se incluye en la ruta — encodearlo defensivamente.
                    val safeName = teamName.replace("/", " ").ifBlank { "Equipo" }
                    navController.navigate("team-detail/$teamId/$safeName/$isDt")
                }
            )
        }
        composable(Screen.Players.route) {
            PlayersScreen(viewModel = koinViewModel { parametersOf(ownerL1Id) }, userRole = userRole)
        }
        composable(Screen.Tournaments.route) {
            TournamentsScreen(viewModel = koinViewModel { parametersOf(ownerL1Id) }, userRole = userRole)
        }
        composable(Screen.Matches.route) {
            MatchesScreen(
                viewModel = koinViewModel { parametersOf(ownerL1Id) },
                refereesViewModel = koinViewModel(),
                userRole = userRole,
                currentUserId = currentUserId,
                onCargarAlineacion = { matchId, teamId ->
                    navController.navigate("match-lineup/$matchId/$teamId")
                },
                onCargarCedula = { matchId ->
                    navController.navigate("referee-sheet/$matchId")
                }
            )
        }
        composable(Screen.Standings.route) {
            StandingsScreen(viewModel = koinViewModel { parametersOf(ownerL1Id) })
        }
        composable(Screen.Users.route) {
            UsersScreen(viewModel = koinViewModel { parametersOf(ownerL1Id) }, userRole = userRole)
        }
        composable(Screen.Suspensions.route) {
            val vm: PlayerSuspensionViewModel = koinViewModel(parameters = { parametersOf(ownerL1Id) })
            PlayerSuspensionsScreen(viewModel = vm, userRole = userRole)
        }
        composable(Screen.Organizations.route) {
            OrganizationsScreen(
                viewModel = koinViewModel(),
                authViewModel = authViewModel,
                onImpersonationStarted = onImpersonationStarted
            )
        }
        composable(
            route = "match-lineup/{matchId}/{teamId}",
            arguments = listOf(
                navArgument("matchId") { type = NavType.StringType },
                navArgument("teamId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val matchId = backStackEntry.arguments?.getString("matchId") ?: return@composable
            val teamId = backStackEntry.arguments?.getString("teamId") ?: return@composable
            val vm: MatchLineupViewModel = koinViewModel(
                parameters = { parametersOf(matchId, teamId, ownerL1Id) }
            )
            MatchLineupScreen(viewModel = vm, onBack = { navController.popBackStack() })
        }
        composable(
            route = "referee-sheet/{matchId}",
            arguments = listOf(navArgument("matchId") { type = NavType.StringType })
        ) { backStackEntry ->
            val matchId = backStackEntry.arguments?.getString("matchId") ?: return@composable
            val vm: RefereeSheetViewModel = koinViewModel(
                parameters = { parametersOf(matchId, ownerL1Id) }
            )
            RefereeSheetScreen(
                viewModel = vm,
                userRole = userRole,
                currentUserId = currentUserId,
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = "team-detail/{teamId}/{teamName}/{isDt}",
            arguments = listOf(
                navArgument("teamId") { type = NavType.StringType },
                navArgument("teamName") { type = NavType.StringType },
                navArgument("isDt") { type = NavType.BoolType }
            )
        ) { backStackEntry ->
            val teamId = backStackEntry.arguments?.getString("teamId") ?: return@composable
            val teamName = backStackEntry.arguments?.getString("teamName") ?: ""
            val isDt = backStackEntry.arguments?.getBoolean("isDt") ?: false
            val vm: TeamStaffViewModel = koinViewModel(parameters = { parametersOf(teamId) })
            TeamDetailScreen(
                teamId = teamId,
                teamName = teamName,
                isCurrentUserDt = isDt,
                userRole = userRole,
                teamStaffViewModel = vm,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Screen.Profile.route) {
            ProfileScreen(
                viewModel = koinViewModel(),
                userName = userName,
                userEmail = userEmail,
                userRole = userRole
            )
        }
    }
}
