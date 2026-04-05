package com.femexfut.android.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.navigation.compose.rememberNavController
import com.femexfut.android.ui.navigation.FemexFutNavHost
import com.femexfut.android.ui.navigation.BottomNavBar
import com.femexfut.android.ui.navigation.Screen
import com.femexfut.android.ui.theme.FemexFutTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FemexFutApp() {
    FemexFutTheme {
        val navController = rememberNavController()
        var isLoggedIn by remember { mutableStateOf(false) }

        if (!isLoggedIn) {
            com.femexfut.android.ui.screens.LoginScreen(
                onLoginSuccess = { isLoggedIn = true }
            )
        } else {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text("FemexFut") },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            titleContentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                },
                bottomBar = { BottomNavBar(navController) }
            ) { innerPadding ->
                FemexFutNavHost(
                    navController = navController,
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }
    }
}
