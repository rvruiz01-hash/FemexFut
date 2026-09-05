package com.femexfut

import com.femexfut.config.DatabaseFactory
import com.femexfut.config.configureAuth
import com.femexfut.config.configureSerialization
import com.femexfut.config.configureStatusPages
import com.femexfut.routes.*
import com.femexfut.services.*
import io.ktor.server.application.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.cors.routing.*
import io.ktor.http.*
import io.ktor.server.routing.*

fun main(args: Array<String>) = EngineMain.main(args)

fun Application.module() {
    DatabaseFactory.init(environment.config)

    configureSerialization()
    configureStatusPages()
    configureAuth(environment.config)

    install(CORS) {
        allowMethod(HttpMethod.Get)
        allowMethod(HttpMethod.Post)
        allowMethod(HttpMethod.Put)
        allowMethod(HttpMethod.Delete)
        allowMethod(HttpMethod.Patch)
        allowHeader(HttpHeaders.Authorization)
        allowHeader(HttpHeaders.ContentType)
        anyHost()
    }

    // Services
    val teamService = TeamService()
    val playerService = PlayerService()
    val tournamentService = TournamentService()
    val matchService = MatchService()
    val dashboardService = DashboardService(teamService, playerService, tournamentService, matchService)
    val fixtureService = FixtureService()
    val syncService = SyncService()

    // D-5: cédula notification stack (email + PDF)
    val emailService = EmailServiceFactory.fromEnv()
    val pdfGenerationService = PdfGenerationService()
    val cedulaNotificationService = CedulaNotificationService(emailService, pdfGenerationService)
    val suspensionService = PlayerSuspensionService()
    val refereeSheetService = RefereeSheetService(suspensionService, pdfGenerationService, cedulaNotificationService)

    routing {
        route("/api/v1") {
            authRoutes()
            organizationRoutes()
            userRoutes()
            teamRoutes()
            playerRoutes()
            tournamentRoutes()
            matchRoutes()
            matchRefereeRoutes()
            teamStaffRoutes()
            matchLineupRoutes()
            refereeSheetRoutes(refereeSheetService, pdfGenerationService)
            playerSuspensionRoutes(suspensionService)
            emailLogRoutes()
            syncRoutes(syncService)
            dashboardRoutes(dashboardService)
            fixtureRoutes(fixtureService)
        }
    }
}
