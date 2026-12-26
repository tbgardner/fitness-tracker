package io.github.tbgardner.fitness.backend.testprovider

import com.amazonaws.services.lambda.runtime.Context
import com.amazonaws.services.lambda.runtime.RequestStreamHandler
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import software.amazon.awssdk.services.dynamodb.DynamoDbClient
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient
import java.io.InputStream
import java.io.OutputStream
import java.time.Clock
import java.util.Base64

/** Environment variables set by the CDK stack (infra/lib/identity/test-provider). */
const val ENV_DATA_TABLE_NAME = "DATA_TABLE_NAME"
const val ENV_SECRET_NAME = "TEST_PROVIDER_SECRET_NAME"

/**
 * Lambda entry point of the stand-in (ARCH-004 D-8), behind a function URL (payload format 2.0):
 * `io.github.tbgardner.fitness.backend.testprovider.TestProviderHandler`.
 */
class TestProviderHandler(private val provider: () -> TestProvider) : RequestStreamHandler {
    constructor() : this({ defaultProvider })

    override fun handleRequest(input: InputStream, output: OutputStream, context: Context) {
        val response = provider().handle(parseEvent(input.readBytes().decodeToString()))
        output.write(responseJson(response).toByteArray())
    }

    private companion object {
        val defaultProvider: TestProvider by lazy {
            val secrets = SecretsManagerClient.create()
            val secretName = requireEnv(ENV_SECRET_NAME)
            val loaded: ProviderSecret by lazy {
                ProviderSecret.load(
                    object : SecretStore {
                        override fun read(): String = secrets.getSecretValue { it.secretId(secretName) }.secretString()

                        override fun write(secretString: String) {
                            secrets.putSecretValue { it.secretId(secretName).secretString(secretString) }
                        }
                    },
                )
            }
            val usage = MonthlyUsage(DynamoDbUsageStore(DynamoDbClient.create(), requireEnv(ENV_DATA_TABLE_NAME)))
            TestProvider({ loaded }, usage, Clock.systemUTC()) { println(it) }
        }

        fun requireEnv(name: String): String = checkNotNull(System.getenv(name)) { "environment variable $name is not set" }
    }
}

/** Reads a function URL event (payload format 2.0). */
fun parseEvent(json: String): HttpRequest {
    val root = Json.parseToJsonElement(json).jsonObject
    val context = root["requestContext"] as? JsonObject
    val http = context?.get("http") as? JsonObject
    val headers = (root["headers"] as? JsonObject).orEmpty().entries.associate { (k, v) -> k.lowercase() to (v as JsonPrimitive).content }
    val query = (root["queryStringParameters"] as? JsonObject).orEmpty().entries.associate { (k, v) -> k to (v as JsonPrimitive).content }
    val rawBody = root.string("body").orEmpty()
    val encoded = (root["isBase64Encoded"] as? JsonPrimitive)?.boolean ?: false
    return HttpRequest(
        method = http?.string("method") ?: "GET",
        path = http?.string("path") ?: root.string("rawPath").orEmpty(),
        host = context?.string("domainName") ?: headers["host"].orEmpty(),
        headers = headers,
        query = query,
        body = if (encoded) String(Base64.getDecoder().decode(rawBody)) else rawBody,
    )
}

/** The function URL response: status, headers and body. */
fun responseJson(response: HttpResponse): String = buildJsonObject {
    put("statusCode", JsonPrimitive(response.status))
    put("headers", buildJsonObject { response.headers.forEach { (k, v) -> put(k, JsonPrimitive(v)) } })
    put("body", JsonPrimitive(response.body))
    put("isBase64Encoded", JsonPrimitive(false))
}.toString()

/**
 * AP-7 in the dev data table: PutItem (conditional for a sign-in) and Query, only on `TESTPROVIDER#<yyyy-MM>`. `PK` =
 * `TESTPROVIDER#<yyyy-MM>`, `SK` = `SEEN#<user name>` or `DELETED#<user name>#<sub>`.
 */
class DynamoDbUsageStore(private val client: DynamoDbClient, private val tableName: String) : UsageStore {
    override fun sortKeys(month: String): List<String> {
        val keys = mutableListOf<String>()
        var start: Map<String, AttributeValue>? = null
        do {
            val page = client.query {
                it.tableName(tableName)
                    .keyConditionExpression("PK = :pk")
                    .expressionAttributeValues(mapOf(":pk" to AttributeValue.fromS(USAGE_PARTITION_PREFIX + month)))
                    .projectionExpression("SK")
                    .consistentRead(true)
                    .exclusiveStartKey(start)
            }
            keys += page.items().map { it.getValue("SK").s() }
            start = page.lastEvaluatedKey().takeIf { it.isNotEmpty() }
        } while (start != null)
        return keys
    }

    override fun putIfAbsent(month: String, sortKey: String) {
        try {
            client.putItem {
                it.tableName(tableName).item(item(month, sortKey)).conditionExpression("attribute_not_exists(PK)")
            }
        } catch (e: ConditionalCheckFailedException) {
            // Another sign-in of the same user counted it first: one unit, as it should be.
        }
    }

    override fun put(month: String, sortKey: String) {
        client.putItem { it.tableName(tableName).item(item(month, sortKey)) }
    }

    private fun item(month: String, sortKey: String) =
        mapOf("PK" to AttributeValue.fromS(USAGE_PARTITION_PREFIX + month), "SK" to AttributeValue.fromS(sortKey))
}
