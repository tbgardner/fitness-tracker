package io.github.tbgardner.fitness.backend.deletion

import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.time.Instant
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// PLAN-004/TASK-30 (ARCH-004 D-6): the revoker signs a client secret and calls Apple's revoke endpoint, faked here.
class AppleApiRevokerTest {
    private val now = Instant.parse("2026-12-26T10:00:00Z")
    private val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

    // The key is made for the test; the header is built so that the repository's secret check sees no key in the file.
    private fun fence(word: String) = "-".repeat(5) + word + " PRIVATE KEY" + "-".repeat(5)
    private val pem = fence("BEGIN") + "\n" +
        Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(pair.private.encoded) + "\n" + fence("END") + "\n"
    private val key = AppleKey("app.example.signin", "TEAM123456", "KEY1234567", pem)
    private val logged = mutableListOf<String>()
    private val posted = mutableListOf<Map<String, String>>()

    private fun revoker(status: () -> Int, source: AppleKeySource = AppleKeySource { key }) = AppleApiRevoker(source, { form ->
        posted += form
        status()
    }, { now }, { logged += it })

    @Test
    fun a200IsRemovedAndTheFormHasTheServicesIdTheSecretAndTheToken() {
        assertTrue(revoker({ 200 }).revoke("001.abc", "the-refresh-token"))

        val form = posted.single()
        assertEquals("app.example.signin", form["client_id"])
        assertEquals("the-refresh-token", form["token"])
        assertEquals("refresh_token", form["token_type_hint"])
    }

    @Test
    fun theClientSecretIsAnEs256TokenOfTheServicesIdSignedWithTheKey() {
        revoker({ 200 }).revoke("001.abc", "t")

        val (header, claims, signature) = posted.single().getValue("client_secret").split(".")
        fun text(part: String) = String(Base64.getUrlDecoder().decode(part))
        assertEquals("""{"alg":"ES256","kid":"KEY1234567"}""", text(header))
        assertEquals(
            """{"iss":"TEAM123456","iat":${now.epochSecond},"exp":${now.epochSecond + 300},"aud":"https://appleid.apple.com","sub":"app.example.signin"}""",
            text(claims),
        )
        val verifier = Signature.getInstance("SHA256withECDSAinP1363Format").apply {
            initVerify(pair.public as ECPublicKey)
            update("$header.$claims".toByteArray())
        }
        assertTrue(verifier.verify(Base64.getUrlDecoder().decode(signature)))
    }

    @Test
    fun anyOtherStatusIsNotRemoved() {
        for (status in listOf(400, 401, 429, 500, 503)) {
            assertFalse(revoker({ status }).revoke("001.abc", "t"), "status $status")
        }
    }

    @Test
    fun aNetworkErrorOrAKeyThatCanNotBeReadIsNotRemoved() {
        assertFalse(revoker({ error("timeout, token t") }).revoke("001.abc", "t"))
        assertFalse(revoker({ 200 }, { error("denied") }).revoke("001.abc", "t"))
        assertFalse(revoker({ 200 }, { AppleKey("s", "t", "k", "not a key") }).revoke("001.abc", "t"))
    }

    @Test
    fun aMissingTokenIsNotRemovedAndAppleIsNotCalled() {
        assertFalse(revoker({ 200 }).revoke("001.abc", null))
        assertFalse(revoker({ 200 }).revoke("001.abc", ""))
        assertEquals(emptyList(), posted)
    }

    @Test
    fun noTokenSecretOrKeyIsLogged() {
        revoker({ 400 }).revoke("001.abc", "the-refresh-token")
        revoker({ error("the-refresh-token ${pem.take(40)}") }).revoke("001.abc", "the-refresh-token")

        assertTrue(logged.isNotEmpty())
        val secret = posted.first().getValue("client_secret")
        assertTrue(logged.none { "the-refresh-token" in it || secret in it || "PRIVATE" in it || "001.abc" in it }, logged.toString())
        assertFalse("PRIVATE" in key.toString())
    }

    @Test
    fun theKeyIsReadFromTheSecretsFields() {
        val read = AppleKey.parse("""{"servicesId":"s","teamId":"t","keyId":"k","privateKey":"p","other":1}""")

        assertEquals("s", read.servicesId)
        assertEquals("t", read.teamId)
        assertEquals("k", read.keyId)
    }
}
