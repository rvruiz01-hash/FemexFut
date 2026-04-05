package com.femexfut.di

import com.femexfut.data.local.DatabaseDriverFactory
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
import com.femexfut.network.SyncApi
import com.femexfut.sync.SyncManager
import org.koin.dsl.module

val sharedModule = module {
    // Database
    single { get<DatabaseDriverFactory>().createDriver() }
    single { FemexFutDatabase(get()) }

    // Repositories
    single<TeamRepository> { TeamRepositoryImpl(get()) }
    single<PlayerRepository> { PlayerRepositoryImpl(get()) }
    single<TournamentRepository> { TournamentRepositoryImpl(get()) }
    single<MatchRepository> { MatchRepositoryImpl(get()) }

    // Network
    single { ApiClient(tokenProvider = get()) }
    single { AuthApi(get()) }
    single { SyncApi(get()) }

    // Sync
    single { SyncManager(get(), get(), get(), get(), get()) }
}
