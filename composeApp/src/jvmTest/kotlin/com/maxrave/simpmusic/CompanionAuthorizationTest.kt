package com.maxrave.simpmusic

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CompanionAuthorizationTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val registryFile: Path
        get() = temporaryFolder.root.toPath().resolve("authorized-companions.json")

    private val request = buildJsonObject {
        put("appId", "streamdeck.test")
        put("appName", "Stream Deck")
        put("appVersion", "1.0")
    }

    @Test
    fun approvalSurvivesRestartAndRevocationRemovesAccess() {
        val file = registryFile
        val authorization = CompanionAuthorization(file)
        assertEquals(403, authorization.request(request).first)

        authorization.open(true)
        val (status, response) = authorization.request(request)
        assertEquals(202, status)
        val bearer = "Bearer ${response.getValue("token").jsonPrimitive.content}"
        assertEquals("pending", authorization.requestStatus(bearer))
        assertFalse(authorization.valid(bearer))

        authorization.decide(response.getValue("code").jsonPrimitive.content, true)
        val restarted = CompanionAuthorization(file)
        assertEquals("approved", restarted.requestStatus(bearer))
        assertTrue(restarted.valid(bearer))
        restarted.expire()
        val companion = restarted.state.value.authorized.single()
        assertTrue(companion.online)
        assertNotNull(companion.lastAccess)

        restarted.revoke("streamdeck.test")
        assertFalse(restarted.valid(bearer))
        assertFalse(CompanionAuthorization(file).valid(bearer))
    }

    @Test
    fun deniedCredentialIsNeverAuthorized() {
        val authorization = CompanionAuthorization(registryFile)
        authorization.open(true)
        val (status, response) = authorization.request(request)
        assertEquals(202, status)
        val bearer = "Bearer ${response.getValue("token").jsonPrimitive.content}"

        authorization.decide(response.getValue("code").jsonPrimitive.content, false)

        assertEquals("denied", authorization.requestStatus(bearer))
        assertFalse(authorization.valid(bearer))
        assertTrue(authorization.state.value.authorized.isEmpty())
    }
}
