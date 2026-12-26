package io.github.tbgardner.fitness.app

import io.github.tbgardner.fitness.app.auth.isProviderCallback
import io.github.tbgardner.fitness.app.auth.withoutCallbackParameters
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WebCallbackTest {
    @Test
    fun aQueryWithCodeAndStateIsACallback() {
        assertTrue(isProviderCallback("?code=abc&state=xyz"))
        assertTrue(isProviderCallback("?error=access_denied&state=xyz"))
        assertFalse(isProviderCallback("?code=abc"))
        assertFalse(isProviderCallback(""))
    }

    @Test
    fun theCallbackParametersLeaveTheAddressAndOthersStay() {
        assertEquals("", withoutCallbackParameters("?code=abc&state=xyz"))
        assertEquals("?a=1", withoutCallbackParameters("?code=abc&a=1&state=xyz&error_description=x"))
    }
}
