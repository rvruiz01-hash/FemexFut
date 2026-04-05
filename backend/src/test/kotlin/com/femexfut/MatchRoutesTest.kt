package com.femexfut

import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.*
import kotlinx.serialization.json.*
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.transactions.transaction
import com.femexfut.models.Seasons
import com.femexfut.models.Tournaments
import java.time.OffsetDateTime
import java.util.UUID
import kotlin.test.*

class MatchRoutesTest {

    private fun createTestSeasonAndTournament(tenantId: String): Pair<String, String> {
        return transaction {
            val now = OffsetDateTime.now()
            val tId = UUID.fromString(tenantId)

            val seasonId = Seasons.insert {
                it[Seasons.tenantId] = tId
                it[name] = "Apertura 2025"
                it[createdAt] = now
                it[updatedAt] = now
                it[lastModifiedAt] = now
            } get Seasons.id

            val tournamentId = Tournaments.insert {
                it[Tournaments.tenantId] = tId
                it[Tournaments.seasonId] = seasonId
                it[name] = "Liga Test"
                it[format] = "LEAGUE"
                it[status] = "ACTIVE"
                it[createdAt] = now
                it[updatedAt] = now
                it[lastModifiedAt] = now
            } get Tournaments.id

            Pair(seasonId.toString(), tournamentId.toString())
        }
    }

    private suspend fun createTeamAndGetId(
        client: io.ktor.client.HttpClient,
        token: String,
        name: String
    ): String {
        val response = client.post("/api/v1/teams") {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody("""{"name":"$name"}""")
        }
        return Json.parseToJsonElement(response.bodyAsText())
            .jsonObject["data"]!!.jsonObject["id"]!!.jsonPrimitive.content
    }

    @Test
    fun `get matches returns empty list`() = testApplication {
        configureTestApp()
        val client = jsonClient()

        val tenantId = createTestTenant()
        val (token, _) = client.registerAndLogin(tenantId = tenantId)

        val response = client.get("/api/v1/matches") {
            header(HttpHeaders.Authorization, "Bearer $token")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        val matches = Json.parseToJsonElement(response.bodyAsText()).jsonObject["data"]!!.jsonArray
        assertEquals(0, matches.size)
    }

    @Test
    fun `create match returns 201`() = testApplication {
        configureTestApp()
        val client = jsonClient()

        val tenantId = createTestTenant()
        val (token, _) = client.registerAndLogin(tenantId = tenantId)
        val (_, tournamentId) = createTestSeasonAndTournament(tenantId)
        val homeTeamId = createTeamAndGetId(client, token, "Home FC")
        val awayTeamId = createTeamAndGetId(client, token, "Away FC")

        val response = client.post("/api/v1/matches") {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody("""{
                "tournamentId":"$tournamentId",
                "homeTeamId":"$homeTeamId",
                "awayTeamId":"$awayTeamId",
                "matchDate":"2025-09-15T18:00:00-06:00",
                "matchday":1
            }""")
        }

        assertEquals(HttpStatusCode.Created, response.status)
        val match = Json.parseToJsonElement(response.bodyAsText()).jsonObject["data"]!!.jsonObject
        assertEquals("SCHEDULED", match["status"]!!.jsonPrimitive.content)
        assertEquals(0, match["homeScore"]!!.jsonPrimitive.int)
        assertEquals(0, match["awayScore"]!!.jsonPrimitive.int)
    }

    @Test
    fun `list matches returns created matches`() = testApplication {
        configureTestApp()
        val client = jsonClient()

        val tenantId = createTestTenant()
        val (token, _) = client.registerAndLogin(tenantId = tenantId)
        val (_, tournamentId) = createTestSeasonAndTournament(tenantId)
        val t1 = createTeamAndGetId(client, token, "Team A")
        val t2 = createTeamAndGetId(client, token, "Team B")
        val t3 = createTeamAndGetId(client, token, "Team C")

        // Create 2 matches
        client.post("/api/v1/matches") {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody("""{"tournamentId":"$tournamentId","homeTeamId":"$t1","awayTeamId":"$t2","matchDate":"2025-09-15T18:00:00-06:00","matchday":1}""")
        }
        client.post("/api/v1/matches") {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody("""{"tournamentId":"$tournamentId","homeTeamId":"$t3","awayTeamId":"$t1","matchDate":"2025-09-22T18:00:00-06:00","matchday":2}""")
        }

        val response = client.get("/api/v1/matches") {
            header(HttpHeaders.Authorization, "Bearer $token")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        val matches = Json.parseToJsonElement(response.bodyAsText()).jsonObject["data"]!!.jsonArray
        assertEquals(2, matches.size)
    }
}
