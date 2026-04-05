package com.femexfut

import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.*
import kotlinx.serialization.json.*
import kotlin.test.*

class AuthRoutesTest {

    @Test
    fun `register creates user and returns tokens`() = testApplication {
        configureTestApp()
        val client = jsonClient()

        val response = client.post("/api/v1/auth/register") {
            contentType(ContentType.Application.Json)
            setBody("""{"email":"new@test.com","password":"Pass1234!","name":"Nuevo Usuario"}""")
        }

        assertEquals(HttpStatusCode.Created, response.status)
        val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
        assertTrue(body["success"]!!.jsonPrimitive.boolean)
        val data = body["data"]!!.jsonObject
        assertNotNull(data["accessToken"])
        assertNotNull(data["refreshToken"])
        assertEquals("new@test.com", data["user"]!!.jsonObject["email"]!!.jsonPrimitive.content)
        assertEquals("Nuevo Usuario", data["user"]!!.jsonObject["name"]!!.jsonPrimitive.content)
    }

    @Test
    fun `register with duplicate email fails`() = testApplication {
        configureTestApp()
        val client = jsonClient()

        // First registration
        client.post("/api/v1/auth/register") {
            contentType(ContentType.Application.Json)
            setBody("""{"email":"dup@test.com","password":"Pass1234!","name":"User 1"}""")
        }

        // Duplicate
        val response = client.post("/api/v1/auth/register") {
            contentType(ContentType.Application.Json)
            setBody("""{"email":"dup@test.com","password":"Pass5678!","name":"User 2"}""")
        }

        assertEquals(HttpStatusCode.BadRequest, response.status)
    }

    @Test
    fun `login with valid credentials returns tokens`() = testApplication {
        configureTestApp()
        val client = jsonClient()

        // Register first
        client.post("/api/v1/auth/register") {
            contentType(ContentType.Application.Json)
            setBody("""{"email":"login@test.com","password":"MyPass123!","name":"Login User"}""")
        }

        // Login
        val response = client.post("/api/v1/auth/login") {
            contentType(ContentType.Application.Json)
            setBody("""{"email":"login@test.com","password":"MyPass123!"}""")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
        assertTrue(body["success"]!!.jsonPrimitive.boolean)
        val data = body["data"]!!.jsonObject
        assertNotNull(data["accessToken"])
        assertNotNull(data["refreshToken"])
        assertEquals("login@test.com", data["user"]!!.jsonObject["email"]!!.jsonPrimitive.content)
    }

    @Test
    fun `login with wrong password returns 401`() = testApplication {
        configureTestApp()
        val client = jsonClient()

        // Register
        client.post("/api/v1/auth/register") {
            contentType(ContentType.Application.Json)
            setBody("""{"email":"wrong@test.com","password":"CorrectPass!","name":"Wrong User"}""")
        }

        // Login with wrong password
        val response = client.post("/api/v1/auth/login") {
            contentType(ContentType.Application.Json)
            setBody("""{"email":"wrong@test.com","password":"WrongPass!"}""")
        }

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun `login with nonexistent email returns 401`() = testApplication {
        configureTestApp()
        val client = jsonClient()

        val response = client.post("/api/v1/auth/login") {
            contentType(ContentType.Application.Json)
            setBody("""{"email":"nobody@test.com","password":"Whatever!"}""")
        }

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun `refresh token returns new tokens`() = testApplication {
        configureTestApp()
        val client = jsonClient()

        // Register and get refresh token
        val registerResponse = client.post("/api/v1/auth/register") {
            contentType(ContentType.Application.Json)
            setBody("""{"email":"refresh@test.com","password":"RefreshMe!","name":"Refresh User"}""")
        }
        val registerData = Json.parseToJsonElement(registerResponse.bodyAsText()).jsonObject["data"]!!.jsonObject
        val refreshToken = registerData["refreshToken"]!!.jsonPrimitive.content

        // Use refresh token
        val response = client.post("/api/v1/auth/refresh") {
            contentType(ContentType.Application.Json)
            setBody("""{"refreshToken":"$refreshToken"}""")
        }

        assertEquals(HttpStatusCode.OK, response.status)
        val body = Json.parseToJsonElement(response.bodyAsText()).jsonObject
        val data = body["data"]!!.jsonObject
        assertNotNull(data["accessToken"])
        assertNotNull(data["refreshToken"])
        // New refresh token should be different
        assertNotEquals(refreshToken, data["refreshToken"]!!.jsonPrimitive.content)
    }

    @Test
    fun `refresh with invalid token returns 401`() = testApplication {
        configureTestApp()
        val client = jsonClient()

        val response = client.post("/api/v1/auth/refresh") {
            contentType(ContentType.Application.Json)
            setBody("""{"refreshToken":"invalid-token-here"}""")
        }

        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }

    @Test
    fun `protected route without token returns 401`() = testApplication {
        configureTestApp()
        val client = jsonClient()

        val response = client.get("/api/v1/teams")
        assertEquals(HttpStatusCode.Unauthorized, response.status)
    }
}
