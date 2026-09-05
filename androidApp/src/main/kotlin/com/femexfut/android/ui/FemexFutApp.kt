package com.femexfut.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.femexfut.android.ui.navigation.FemexFutNavHost
import com.femexfut.android.ui.navigation.Screen
import com.femexfut.android.ui.navigation.navItemsForRole
import com.femexfut.android.ui.navigation.startDestinationForRole
import com.femexfut.android.ui.theme.FemexFutTheme
import com.femexfut.android.ui.viewmodel.AuthViewModel
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FemexFutApp() {
    FemexFutTheme {
        val authViewModel: AuthViewModel = koinViewModel()
        val authState by authViewModel.uiState.collectAsState()
        val navController = rememberNavController()

        // SUPER_ADMIN puede entrar sin ownerL1Id (sólo gestiona organizaciones).
        // El resto sí requiere tenant.
        val isSuperAdmin = authState.userRole == "SUPER_ADMIN"
        val canEnterApp = authState.isAuthenticated &&
            (isSuperAdmin || authState.ownerL1Id != null)

        if (!canEnterApp) {
            com.femexfut.android.ui.screens.LoginScreen(viewModel = authViewModel)
            return@FemexFutTheme
        }

        // ownerL1Id efectivo: si SUPER_ADMIN impersona, usa el id de la org; si no,
        // usa el suyo. Para SUPER_ADMIN sin impersonar, las pantallas tenant-scoped
        // no aparecen en el drawer, así que pasamos string vacío.
        val effectiveOwnerL1Id = authState.effectiveOwnerL1Id ?: ""
        val effectiveRole = authState.effectiveRole
        val isImpersonating = authState.isImpersonating

        val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
        val scope = rememberCoroutineScope()
        val backStack by navController.currentBackStackEntryAsState()
        val currentRoute = backStack?.destination?.route

        val items = navItemsForRole(authState.userRole, isImpersonating)
        val startRoute = startDestinationForRole(authState.userRole, isImpersonating)

        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet {
                    DrawerHeader(
                        userName = authState.userName,
                        userRole = authState.userRole,
                        impersonatedOrgName = authState.impersonatedOrgName,
                        onStopImpersonation = {
                            authViewModel.stopImpersonation()
                            scope.launch { drawerState.close() }
                            navController.navigate(Screen.Organizations.route) {
                                popUpTo(navController.graph.id) { inclusive = true }
                            }
                        }
                    )
                    HorizontalDivider()
                    Spacer(Modifier.height(8.dp))
                    items.forEach { screen ->
                        NavigationDrawerItem(
                            icon = { Icon(screen.icon, contentDescription = null) },
                            label = { Text(screen.title) },
                            selected = currentRoute == screen.route,
                            onClick = {
                                scope.launch { drawerState.close() }
                                navController.navigate(screen.route) {
                                    popUpTo(startRoute) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    HorizontalDivider()
                    NavigationDrawerItem(
                        icon = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null) },
                        label = { Text("Cerrar sesión") },
                        selected = false,
                        onClick = {
                            scope.launch { drawerState.close() }
                            authViewModel.logout()
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }
        ) {
            Scaffold(
                topBar = {
                    Column {
                        TopAppBar(
                            title = { Text("FemexFut") },
                            navigationIcon = {
                                IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                    Icon(Icons.Default.Menu, contentDescription = "Menú")
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                titleContentColor = MaterialTheme.colorScheme.onPrimary,
                                navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                                actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                        if (isImpersonating) {
                            Surface(
                                color = Color(0xFFFFFBEB),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Visibility, null, tint = Color(0xFFB45309))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "Viendo como: ${authState.impersonatedOrgName}",
                                        color = Color(0xFF78350F),
                                        modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    TextButton(onClick = {
                                        authViewModel.stopImpersonation()
                                        navController.navigate(Screen.Organizations.route) {
                                            popUpTo(navController.graph.id) { inclusive = true }
                                        }
                                    }) { Text("Volver") }
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                FemexFutNavHost(
                    navController = navController,
                    ownerL1Id = effectiveOwnerL1Id,
                    userRole = effectiveRole,
                    currentUserId = authState.userId,
                    userName = authState.userName,
                    userEmail = authState.userEmail,
                    isImpersonating = isImpersonating,
                    authViewModel = authViewModel,
                    onImpersonationStarted = {
                        navController.navigate(Screen.Dashboard.route) {
                            popUpTo(navController.graph.id) { inclusive = true }
                        }
                    },
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }
    }
}

@Composable
private fun DrawerHeader(
    userName: String?,
    userRole: String?,
    impersonatedOrgName: String?,
    onStopImpersonation: () -> Unit
) {
    Column(modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = (userName?.firstOrNull()?.uppercase() ?: "?"),
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = userName ?: "Usuario",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = roleLabel(userRole),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (impersonatedOrgName != null) {
            Spacer(Modifier.height(10.dp))
            Surface(
                color = Color(0xFFFFFBEB),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text("Viendo como",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF78350F))
                    Text(impersonatedOrgName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF78350F))
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = onStopImpersonation) {
                        Text("Volver al modo SUPER_ADMIN")
                    }
                }
            }
        }
    }
}

private fun roleLabel(role: String?): String = when (role) {
    "SUPER_ADMIN" -> "Super Admin"
    "ADMIN_L1" -> "Admin L1"
    "ADMIN_L2" -> "Admin L2"
    "DT" -> "Director Técnico"
    "ARBITRO" -> "Árbitro"
    "VISOR" -> "Visor"
    null -> ""
    else -> role
}
