package io.github.tbgardner.fitness.app

import io.github.tbgardner.fitness.app.auth.signInStartPage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SignInStartPageTest {
    @Test
    fun theStartPageIsOnTheWebHostOfTheAuthDomain() {
        assertEquals("https://fiare.app/sign-in-start.html", signInStartPage("auth.fiare.app"))
        assertEquals("https://dev.fiare.app/sign-in-start.html", signInStartPage("auth.dev.fiare.app"))
    }

    @Test
    fun thereIsNoStartPageForTheLocalFakeOrNoDomain() {
        assertNull(signInStartPage("localhost:8080"))
        assertNull(signInStartPage("127.0.0.1:9000"))
        assertNull(signInStartPage(""))
        assertNull(signInStartPage("auth."))
    }
}
