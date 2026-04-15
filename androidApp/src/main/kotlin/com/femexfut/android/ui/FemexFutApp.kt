package com.femexfut.android.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.navigation.compose.rememberNavController
import com.femexfut.android.ui.navigation.BottomNavBar
import com.femexfut.android.ui.navigation.FemexFutNavHost
import com.femexfut.android.ui.theme.FemexFutTheme
import com.femexfut.android.ui.viewmodel.AuthViewModel
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FemexFutApp() {
    FemexFutTheme {
        val authViewModel: AuthViewModel = koinViewModel()
        val authState by authViewModel.uiState.collectAsState()
        val navController = rememberNavController()

        val tenantId = authState.tenantId
        if (!authState.isAuthenticated || tenantId == null) {
            com.femexfut.android.ui.screens.LoginScreen(viewModel = authViewModel)
        } else {
            // tenantId is smart-cast to non-null String here
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text("FemexFut") },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            titleContentColor = MaterialTheme.colorScheme.onPrimary,
                            actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        actions = {
                            IconButton(onClick = { authViewModel.logout() }) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = "Cerrar sesion"
                                )
                            }
                        }
                    )
                },
                bottomBar = { BottomNavBar(navController) }
            ) { innerPadding ->
                FemexFutNavHost(
                    navController = navController,
                    tenantId = tenantId,
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }
    }
}
