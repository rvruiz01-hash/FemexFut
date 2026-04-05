package com.femexfut

import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.*
import kotlinx.serialization.json.*
import kotlin.test.*

class PlayerRoutesTest {

    private suspend fun createTeamAndGetId(
        client: io.ktor.client.HttpClient,
        token: String,
        name: String = "Test Team"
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
    fun `create player returns 201`() = testApplication {
        configureTestApp()
        val client = jsonClient()

        val tenantId = createTestTenant()
        val (token, _) = client.registerAndLogin(tenantId = tenantId)
        val teamId = createTeamAndGetId(client, token)

        val response = client.post("/api/v1/players") {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody("""{"teamId":"$teamId","name":"Marco Hernandez","jerseyNumber":1,"position":"GK"}""")
        }

        assertEquals(HttpStatusCode.Created, response.status)
        val player = Json.parseToJsonElement(response.bodyAsText()).jsonObject["data"]!!.jsonObject
        assertEquals("Marco Hernandez", player["name"]!!.jsonPrimitive.content)
        assertEquals("GK", player["position"]!!.jsonPrimitive.content)
        assertEquals(1, player["jerseyNumber"]!!.jsonPrimitive.int)
    }

    @Test
    fun `get players returns list`() = testApplication {
        configureTestApp()
        val client = jsonClient()

        val tenantId = createTestTenant()
        val (token, _) = client.registerAndLogin(tenantId = tenantId)
        val teamId = createTeamAndGetId(client, token)

        // Create 2 players
        listOf("Diego Torres" to "DEF", "Luis Morales" to "MID").forEach { (name, pos) ->
            client.post("/api/v1/players") {
                header(HttpHeaders.Authorization, "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody("""{"teamId":"$teamId","name":"$name","position":"$pos"}""")
            }
        }

        val response = client.get("/api/v1/players") {
            header(HttpHeaders.Authorization, "Bearer $token")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        val players = Json.parseToJsonElement(response.bodyAsText()).jsonObject["data"]!!.jsonArray
        assertEquals(2, players.size)
    }

    @Test
    fun `get players filtered by team`() = testApplication {
        configureTestApp()
        val client = jsonClient()

        val tenantId = createTestTenant()
        val (token, _) = client.registerAndLogin(tenantId = tenantId)
        val team1Id = createTeamAndGetId(client, token, "Aguilas")
        val team2Id = createTeamAndGetId(client, token, "Lobos")

        // Create players in different teams
        client.post("/api/v1/players") {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody("""{"teamId":"$team1Id","name":"Player A","position":"FWD"}""")
        }
        client.post("/api/v1/players") {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody("""{"teamId":"$team2Id","name":"Player B","position":"DEF"}""")
        }

        // Filter by team1
        val response = client.get("/api/v1/players?teamId=$team1Id") {
            header(HttpHeaders.Authorization, "Bearer $token")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        val players = Json.parseToJsonElement(response.bodyAsText()).jsonObject["data"]!!.jsonArray
        assertEquals(1, players.size)
        assertEquals("Player A", players[0].jsonObject["name"]!!.jsonPrimitive.content)
    }
}
