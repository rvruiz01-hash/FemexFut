package com.femexfut.di

import com.femexfut.data.local.DatabaseDriverFactory
import com.femexfut.data.local.MatchLocalDataSource
import com.femexfut.data.local.PlayerLocalDataSource
import com.femexfut.data.local.TeamLocalDataSource
import com.femexfut.data.local.TournamentLocalDataSource
import com.femexfut.data.repository.MatchLineupRepository
import com.femexfut.data.repository.MatchRepository
import com.femexfut.data.repository.PlayerRepository
import com.femexfut.data.repository.PlayerSuspensionRepository
import com.femexfut.data.repository.RefereeSheetRepository
import com.femexfut.data.repository.TeamRepository
import com.femexfut.data.repository.TeamStaffRepository
import com.femexfut.data.repository.TournamentRepository
import com.femexfut.data.repository.impl.MatchLineupRepositoryImpl
import com.femexfut.data.repository.impl.MatchRepositoryImpl
import com.femexfut.data.repository.impl.PlayerRepositoryImpl
import com.femexfut.data.repository.impl.PlayerSuspensionRepositoryImpl
import com.femexfut.data.repository.impl.RefereeSheetRepositoryImpl
import com.femexfut.data.repository.impl.TeamRepositoryImpl
import com.femexfut.data.repository.impl.TeamStaffRepositoryImpl
import com.femexfut.data.repository.impl.TournamentRepositoryImpl
import com.femexfut.db.FemexFutDatabase
import com.femexfut.network.ApiClient
import com.femexfut.network.AuthApi
import com.femexfut.network.DashboardApi
import com.femexfut.network.MatchApi
import com.femexfut.network.MatchLineupApi
import com.femexfut.network.MatchRefereeApi
import com.femexfut.network.PlayerSuspensionApi
import com.femexfut.network.RefereeSheetApi
import com.femexfut.network.TeamStaffApi
import com.femexfut.network.MeApi
import com.femexfut.network.PlayerApi
import com.femexfut.network.SyncApi
import com.femexfut.network.TeamApi
import com.femexfut.network.TournamentApi
import com.femexfut.network.OrganizationApi
import com.femexfut.network.UserApi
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
    single { MatchRefereeApi(get()) }
    single { TeamStaffApi(get()) }
    single { MatchLineupApi(get()) }
    single { RefereeSheetApi(get()) }
    single { PlayerSuspensionApi(get()) }
    single { DashboardApi(get()) }
    single { UserApi(get()) }
    single { OrganizationApi(get()) }
    single { MeApi(get()) }

    // Repositories — Phase 1: all screens use HTTP-only implementations.
    single<TeamRepository> { TeamRepositoryImpl(get()) }
    single<PlayerRepository> { PlayerRepositoryImpl(get()) }
    // Match primero porque Tournament lo necesita inyectado para refrescar
    // matches después de generate-fixtures (la pantalla de Partidos se entera
    // del cambio sin que el user tenga que hacer pull-to-refresh).
    single<MatchRepository> { MatchRepositoryImpl(get()) }
    single<TournamentRepository> { TournamentRepositoryImpl(get(), get()) }
    single<TeamStaffRepository> { TeamStaffRepositoryImpl(get()) }
    single<MatchLineupRepository> { MatchLineupRepositoryImpl(get()) }
    single<RefereeSheetRepository> { RefereeSheetRepositoryImpl(get()) }
    single<PlayerSuspensionRepository> { PlayerSuspensionRepositoryImpl(get()) }

    // Sync (inactive in Phase 1; SyncViewModel exists but is not wired into UI)
    single { SyncManager(get(), get(), get(), get(), get()) }
}
