package com.femexfut.android.di

import com.femexfut.android.ui.viewmodel.*
import com.femexfut.android.util.ConnectivityObserver
import com.femexfut.data.local.DatabaseDriverFactory
import com.femexfut.network.TokenProvider
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val appModule = module {
    // Platform-specific: Android database driver
    single { DatabaseDriverFactory(androidContext()) }

    // Persistencia de sesión (SharedPreferences) — sobrevive a cold starts.
    single { SessionStore(androidContext()) }

    // Token provider para el API client. Lee/escribe a SessionStore para que
    // los tokens persistan después de cerrar la app.
    single<TokenProvider> { AndroidTokenProvider(get()) }

    // Connectivity observer
    single { ConnectivityObserver(androidContext()) }

    // ViewModels
    viewModel { AuthViewModel(get(), get(), get(), get()) }
    viewModel { DashboardViewModel(get()) }
    viewModel { OrganizationsViewModel(get()) }
    viewModel { params -> TeamsViewModel(get(), get(), ownerL1Id = params.get()) }
    viewModel { params -> PlayersViewModel(get(), get(), get(), ownerL1Id = params.get()) }
    viewModel { params -> TournamentsViewModel(get(), ownerL1Id = params.get()) }
    viewModel { params -> MatchesViewModel(get(), get(), get(), ownerL1Id = params.get()) }
    viewModel { MatchRefereesViewModel(get(), get()) }
    viewModel { params -> StandingsViewModel(get(), get(), ownerL1Id = params.get()) }
    viewModel { params -> UsersViewModel(get(), get(), ownerL1Id = params.get()) }
    viewModel { ProfileViewModel(get()) }
    viewModel { SyncViewModel(get(), get()) }
    viewModel { params -> TeamStaffViewModel(get(), teamId = params.get()) }
    viewModel { params -> PlayerSuspensionViewModel(get(), get(), get(), ownerL1Id = params.get()) }
    viewModel { params ->
        MatchLineupViewModel(
            get(), get(), get(), get(), get(), get(),
            matchId = params.get(0),
            teamId = params.get(1),
            ownerL1Id = params.get(2)
        )
    }
    viewModel { params ->
        RefereeSheetViewModel(
            get(), get(), get(), get(), get(),
            matchId = params.get(0),
            ownerL1Id = params.get(1)
        )
    }
}

/**
 * TokenProvider con respaldo en SharedPreferences vía [SessionStore].
 *
 * `getAccessToken()` / `getRefreshToken()` son sync porque se llaman en cada
 * request HTTP — leer de SharedPreferences es sync por API y rápido (cache en
 * memoria). Las escrituras `saveTokens` / `clearTokens` usan apply() así que
 * son no bloqueantes.
 */
class AndroidTokenProvider(private val sessionStore: SessionStore) : TokenProvider {

    override fun getAccessToken(): String? = sessionStore.accessToken
    override fun getRefreshToken(): String? = sessionStore.refreshToken

    override suspend fun saveTokens(access: String, refresh: String) {
        sessionStore.accessToken = access
        sessionStore.refreshToken = refresh
    }

    override suspend fun clearTokens() {
        sessionStore.accessToken = null
        sessionStore.refreshToken = null
    }
}
