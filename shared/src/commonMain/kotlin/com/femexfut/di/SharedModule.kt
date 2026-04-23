package com.femexfut.di

import com.femexfut.data.local.DatabaseDriverFactory
import com.femexfut.data.local.MatchLocalDataSource
import com.femexfut.data.local.PlayerLocalDataSource
import com.femexfut.data.local.TeamLocalDataSource
import com.femexfut.data.local.TournamentLocalDataSource
import com.femexfut.data.repository.MatchRepository
import com.femexfut.data.repository.PlayerRepository
import com.femexfut.data.repository.TeamRepository
import com.femexfut.data.repository.TournamentRepository
import com.femexfut.data.repository.impl.MatchRepositoryImpl
import com.femexfut.data.repository.impl.PlayerRepositoryImpl
import com.femexfut.data.repository.impl.TeamRepositoryImpl
import com.femexfut.data.repository.impl.TournamentRepositoryImpl
import com.femexfut.db.FemexFutDatabase
import com.femexfut.network.ApiClient
import com.femexfut.network.AuthApi
import com.femexfut.network.DashboardApi
import com.femexfut.network.MatchApi
import com.femexfut.network.PlayerApi
import com.femexfut.network.SyncApi
import com.femexfut.network.TeamApi
import com.femexfut.network.TournamentApi
import com.femexfut.sync.SyncManager
import org.koin.dsl.module

val sharedModule = module {
    // Database
    single { get<DatabaseDriverFactory>().createDriver() }
    single { FemexFutDatabase(get()) }

    // Local data sources (Phase 2 offline-first cache; not active yet)
    single { TeamLocalDataSource(get()) }
    single { PlayerLocalDataSource(get()) }
    single { TournamentLocalDataSource(get()) }
    single { MatchLocalDataSource(get()) }

    // Network
    single { ApiClient(tokenProvider = get()) }
    single { AuthApi(get()) }
    single { SyncApi(get()) }
    single { TeamApi(get()) }
    single { PlayerApi(get()) }
    single { TournamentApi(get()) }
    single { MatchApi(get()) }
    single { DashboardApi(get()) }

    // Repositories — Phase 1: all screens use HTTP-only implementations.
    single<TeamRepository> { TeamRepositoryImpl(get()) }
    single<PlayerRepository> { PlayerRepositoryImpl(get()) }
    single<TournamentRepository> { TournamentRepositoryImpl(get()) }
    single<MatchRepository> { MatchRepositoryImpl(get()) }

    // Sync (inactive in Phase 1; SyncViewModel exists but is not wired into UI)
    single { SyncManager(get(), get(), get(), get(), get()) }
}
