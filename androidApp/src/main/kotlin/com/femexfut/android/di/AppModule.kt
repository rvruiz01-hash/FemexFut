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

    // Token provider for API client
    single<TokenProvider> { AndroidTokenProvider() }

    // Connectivity observer
    single { ConnectivityObserver(androidContext()) }

    // ViewModels
    viewModel { AuthViewModel(get(), get()) }
    viewModel { DashboardViewModel(get()) }
    viewModel { params -> TeamsViewModel(get(), tenantId = params.get()) }
    viewModel { params -> PlayersViewModel(get(), get(), tenantId = params.get()) }
    viewModel { params -> TournamentsViewModel(get(), tenantId = params.get()) }
    viewModel { params -> MatchesViewModel(get(), get(), get(), tenantId = params.get()) }
    viewModel { SyncViewModel(get(), get()) }
}

/**
 * Simple token provider that stores tokens in memory.
 * In production, use EncryptedSharedPreferences.
 */
class AndroidTokenProvider : TokenProvider {
    private var accessToken: String? = null
    private var refreshToken: String? = null

    override fun getAccessToken(): String? = accessToken
    override fun getRefreshToken(): String? = refreshToken

    override suspend fun saveTokens(access: String, refresh: String) {
        accessToken = access
        refreshToken = refresh
    }

    override suspend fun clearTokens() {
        accessToken = null
        refreshToken = null
    }
}
