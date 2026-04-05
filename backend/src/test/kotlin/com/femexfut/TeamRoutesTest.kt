package com.femexfut

import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.*
import kotlinx.serialization.json.*
import kotlin.test.*

class TeamRoutesTest {

    @Test
    fun `get teams returns empty list initially`() = testApplication {
        configureTestApp()
        val client = jsonClient()

        val tenantId = createTestTenant()
        val (token, _) = client.registerAndLogin(tenantId = tenantId)

        val response = client.get("/api/v1/teams") {
            header(HttpHeaders.Authorization, "Bearer $token")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
        assertTrue(body["success"]!!.jsonPrimitive.boolean)
        val data = body["data"]!!.jsonArray
        assertEquals(0, data.size)
    }

    @Test
    fun `create team returns 201 with team data`() = testApplication {
        configureTestApp()
        val client = jsonClient()

        val tenantId = createTestTenant()
        val (token, _) = client.registerAndLogin(tenantId = tenantId)

        val response = client.post("/api/v1/teams") {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody("""{"name":"Aguilas Doradas","shortName":"AGD","colors":"{\"primary\":\"#FFD700\"}"}""")
        }

        assertEquals(HttpStatusCode.Created, response.status)
        val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
        assertTrue(body["success"]!!.jsonPrimitive.boolean)
        val team = body["data"]!!.jsonObject
        assertEquals("Aguilas Doradas", team["name"]!!.jsonPrimitive.content)
        assertEquals("AGD", team["shortName"]!!.jsonPrimitive.content)
        assertNotNull(team["id"])
    }

    @Test
    fun `get team by id returns the team`() = testApplication {
        configureTestApp()
        val client = jsonClient()

        val tenantId = createTestTenant()
        val (token, _) = client.registerAndLogin(tenantId = tenantId)

        // Create team
        val createResponse = client.post("/api/v1/teams") {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody("""{"name":"Lobos Plateados","shortName":"LPL"}""")
        }
        val teamId = Json.parseToJsonElement(createResponse.bodyAsText())
            .jsonObject["data"]!!.jsonObject["id"]!!.jsonPrimitive.content

        // Get by ID
        val response = client.get("/api/v1/teams/$teamId") {
            header(HttpHeaders.Authorization, "Bearer $token")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        val team = Json.parseToJsonElement(response.bodyAsText()).jsonObject["data"]!!.jsonObject
        assertEquals("Lobos Plateados", team["name"]!!.jsonPrimitive.content)
    }

    @Test
    fun `update team changes values`() = testApplication {
        configureTestApp()
        val client = jsonClient()

        val tenantId = createTestTenant()
        val (token, _) = client.registerAndLogin(tenantId = tenantId)

        // Create
        val createResponse = client.post("/api/v1/teams") {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody("""{"name":"Old Name","shortName":"OLD"}""")
        }
        val teamId = Json.parseToJsonElement(createResponse.bodyAsText())
            .jsonObject["data"]!!.jsonObject["id"]!!.jsonPrimitive.content

        // Update
        val response = client.put("/api/v1/teams/$teamId") {
            header(HttpHeaders.Authorization, "Bearer $token")
            contentType(ContentType.Application.Json)
            setBody("""{"name":"New Name","shortName":"NEW"}""")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        val team = Json.parseToJsonElement(response.bodyAsText()).jsonObject["data"]!!.jsonObject
        assertEquals("New Name", team["name"]!!.jsonPrimitive.content)
        assertEquals("NEW", team["shortName"]!!.jsonPrimitive.content)
    }

    @Test
    fun `get nonexistent team returns 404`() = testApplication {
        configureTestApp()
        val client = jsonClient()

        val tenantId = createTestTenant()
        val (token, _) = client.registerAndLogin(tenantId = tenantId)

        val response = client.get("/api/v1/teams/00000000-0000-0000-0000-000000000000") {
            header(HttpHeaders.Authorization, "Bearer $token")
        }

        assertEquals(HttpStatusCode.NotFound, response.status)
    }

    @Test
    fun `list teams returns created teams`() = testApplication {
        configureTestApp()
        val client = jsonClient()

        val tenantId = createTestTenant()
        val (token, _) = client.registerAndLogin(tenantId = tenantId)

        // Create 3 teams
        repeat(3) { i ->
            client.post("/api/v1/teams") {
                header(HttpHeaders.Authorization, "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody("""{"name":"Team ${i + 1}"}""")
            }
        }

        val response = client.get("/api/v1/teams") {
            header(HttpHeaders.Authorization, "Bearer $token")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        val teams = Json.parseToJsonElement(response.bodyAsText()).jsonObject["data"]!!.jsonArray
        assertEquals(3, teams.size)
    }
}
