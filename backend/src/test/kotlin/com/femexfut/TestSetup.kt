package com.femexfut

import com.femexfut.config.configureSerialization
import com.femexfut.config.configureStatusPages
import com.femexfut.config.configureAuth
import com.femexfut.models.*
import com.femexfut.routes.*
import com.femexfut.services.*
import io.ktor.client.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.plugins.cors.routing.*
import io.ktor.server.routing.*
import io.ktor.server.testing.*
import kotlinx.serialization.json.*
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.transactions.transaction

/**
 * Test helper: configures an in-memory H2 database with Exposed tables (bypassing Flyway
 * because the migrations use PostgreSQL-specific SQL). Then wires up the full Ktor app.
 */
fun ApplicationTestBuilder.configureTestApp() {
    environment {
        config = io.ktor.server.config.MapApplicationConfig(
            "database.url" to "jdbc:h2:mem:test_${System.nanoTime()};DB_CLOSE_DELAY=-1;MODE=PostgreSQL",
            "database.driver" to "org.h2.Driver",
            "database.user" to "sa",
            "database.password" to "",
            "database.maxPoolSize" to "5",
            "jwt.secret" to "test-secret-key-for-testing-only",
            "jwt.issuer" to "femexfut-test",
            "jwt.audience" to "femexfut-test-users",
            "jwt.realm" to "FemexFut-Test",
            "jwt.accessTokenExpiry" to "900000",
            "jwt.refreshTokenExpiry" to "2592000000"
        )
    }

    application {
        // Init DB with Exposed SchemaUtils (not Flyway)
        val dbUrl = environment.config.property("database.url").getString()
        Database.connect(dbUrl, driver = "org.h2.Driver", user = "sa", password = "")
        transaction {
            SchemaUtils.create(
                Tenants, Users, Teams, Players, Seasons, Tournaments,
                Venues, Referees, Matches, MatchEvents
            )
        }

        configureSerialization()
        configureStatusPages()
        configureAuth(environment.config)

        install(CORS) {
            allowMethod(HttpMethod.Get)
            allowMethod(HttpMethod.Post)
            allowMethod(HttpMethod.Put)
            allowMethod(HttpMethod.Delete)
            allowHeader(HttpHeaders.Authorization)
            allowHeader(HttpHeaders.ContentType)
            anyHost()
        }

        val teamService = TeamService()
        val playerService = PlayerService()
        val tournamentService = TournamentService()
        val matchService = MatchService()
        val dashboardService = DashboardService(teamService, playerService, tournamentService, matchService)
        val fixtureService = FixtureService()
        val syncService = SyncService()

        routing {
            route("/api/v1") {
                authRoutes()
                teamRoutes()
                playerRoutes()
                tournamentRoutes()
                matchRoutes()
                syncRoutes(syncService)
                dashboardRoutes(dashboardService)
                fixtureRoutes(fixtureService)
            }
        }
    }
}

/**
 * Creates a JSON-aware HttpClient for sending test requests.
 */
fun ApplicationTestBuilder.jsonClient(): HttpClient {
    return createClient {
        install(ContentNegotiation) {
            json(Json {
                prettyPrint = true
                isLenient = true
                ignoreUnknownKeys = true
                encodeDefaults = true
            })
        }
    }
}

/**
 * Registers a user, creates a tenant, and returns the access token + tenant ID.
 */
suspend fun HttpClient.registerAndLogin(
    email: String = "test@femexfut.com",
    password: String = "Test1234!",
    name: String = "Test User",
    tenantId: String? = null
): Pair<String, String?> {
    // Register
    val registerResponse = post("/api/v1/auth/register") {
        contentType(ContentType.Application.Json)
        setBody("""{"email":"$email","password":"$password","name":"$name"${if (tenantId != null) ""","tenantId":"$tenantId"""" else ""}}""")
    }

    val body = Json.parseToJsonElement(registerResponse.bodyAsText()).jsonObject
    val data = body["data"]!!.jsonObject
    val accessToken = data["accessToken"]!!.jsonPrimitive.content
    val userTenantId = data["user"]?.jsonObject?.get("tenantId")?.jsonPrimitive?.contentOrNull
    return Pair(accessToken, userTenantId)
}

/**
 * Creates a tenant directly in the database and returns its UUID.
 */
fun createTestTenant(name: String = "Test Liga", slug: String = "test-liga"): String {
    return transaction {
        val now = java.time.OffsetDateTime.now()
        Tenants.insert {
            it[Tenants.name] = name
            it[Tenants.slug] = slug
            it[Tenants.createdAt] = now
            it[Tenants.updatedAt] = now
            it[Tenants.lastModifiedAt] = now
        } get Tenants.id
    }.toString()
}
