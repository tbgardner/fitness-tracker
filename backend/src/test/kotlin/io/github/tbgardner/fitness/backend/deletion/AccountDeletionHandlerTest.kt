package io.github.tbgardner.fitness.backend.deletion

import com.amazonaws.services.lambda.runtime.Context
import com.amazonaws.services.lambda.runtime.LambdaLogger
import io.github.tbgardner.fitness.backend.api.EMAIL
import io.github.tbgardner.fitness.backend.api.USER_ID
import software.amazon.awssdk.services.lambda.LambdaClient
import software.amazon.awssdk.services.lambda.model.InvocationType
import software.amazon.awssdk.services.lambda.model.InvokeRequest
import software.amazon.awssdk.services.lambda.model.InvokeResponse
import java.io.ByteArrayOutputStream
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

// PLAN-001/TASK-32: how the API function starts the deletion function and what that function reads, logs and throws.
class AccountDeletionHandlerTest {
    private val deletion = AccountDeletion(USER_ID, "00000000-0000-4000-8000-0000000000aa")
    private val logged = StringBuilder()

    private val context =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Context::class.java)) { _, method, _ ->
            when (method.name) {
                "getAwsRequestId" -> "invocation-1"
                "getLogger" -> object : LambdaLogger {
                    override fun log(message: String) {
                        logged.append(message)
                    }

                    override fun log(message: ByteArray) {
                        logged.append(message.decodeToString())
                    }
                }
                else -> error("not used: ${method.name}")
            }
        } as Context

    private class FakeLambda : LambdaClient {
        val requests = mutableListOf<InvokeRequest>()

        override fun invoke(request: InvokeRequest): InvokeResponse {
            requests += request
            return InvokeResponse.builder().statusCode(202).build()
        }

        override fun serviceName() = "lambda"

        override fun close() = Unit
    }

    private fun handler(data: UserData, removed: MutableList<String> = mutableListOf()) =
        AccountDeletionHandler(DeleteAccount(data) { removed += it })

    private val noData = object : UserData {
        override fun deleteProfile(userId: String) = Unit

        override fun deleteAll(userId: String) = Unit
    }

    @Test
    fun theDeletionFunctionIsInvokedAsynchronouslyWithTheAccountItDeletes() {
        val lambda = FakeLambda()

        LambdaDeletionStarter(lambda, "deletion-function").start(deletion)

        val request = lambda.requests.single()
        assertEquals("deletion-function", request.functionName())
        assertEquals(InvocationType.EVENT, request.invocationType())
        val removed = mutableListOf<String>()
        handler(noData, removed).handleRequest(request.payload().asInputStream(), ByteArrayOutputStream(), context)
        assertEquals(listOf(deletion.username), removed)
        assertTrue(""""userId":"$USER_ID"""" in logged && """"requestId":"invocation-1"""" in logged)
    }

    @Test
    fun aFailedRunIsThrownForLambdaToRepeatWithoutTheCausesMessage() {
        val failing = object : UserData by noData {
            override fun deleteAll(userId: String): Unit = throw RuntimeException("something about $EMAIL")
        }

        val thrown =
            assertFailsWith<IllegalStateException> {
                handler(failing).handleRequest(deletion.toEvent().byteInputStream(), ByteArrayOutputStream(), context)
            }

        assertNull(thrown.cause)
        assertTrue(EMAIL !in thrown.message.orEmpty() && EMAIL !in logged)
        assertTrue(""""level":"ERROR"""" in logged && USER_ID in logged)
    }

    @Test
    fun anEventThatNamesNoUserDeletesNothing() {
        for (event in listOf("{}", """{"userId":"","username":""}""", "not json")) {
            val removed = mutableListOf<String>()

            assertFailsWith<IllegalStateException>(event) {
                handler(noData, removed).handleRequest(event.byteInputStream(), ByteArrayOutputStream(), context)
            }

            assertTrue(removed.isEmpty(), event)
        }
    }
}
