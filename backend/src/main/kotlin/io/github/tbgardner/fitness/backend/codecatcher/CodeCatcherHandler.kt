package io.github.tbgardner.fitness.backend.codecatcher

import com.amazonaws.encryptionsdk.AwsCrypto
import com.amazonaws.encryptionsdk.CommitmentPolicy
import com.amazonaws.encryptionsdk.kmssdkv2.KmsMasterKeyProvider
import com.amazonaws.services.lambda.runtime.Context
import com.amazonaws.services.lambda.runtime.RequestStreamHandler
import software.amazon.awssdk.services.dynamodb.DynamoDbClient
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import java.io.InputStream
import java.io.OutputStream
import java.time.Clock
import java.util.Base64

/** Environment variable with the name of the code table, `fitness-test-codes-dev` (set by the CDK stack). */
const val ENV_CODE_TABLE_NAME = "CODE_TABLE_NAME"

/** Environment variable with the ARN of the KMS key Cognito encrypts codes with (set by the CDK stack). */
const val ENV_CODE_KEY_ARN = "CODE_KEY_ARN"

/**
 * Lambda entry point of the dev code catcher (DES-001 §10): `io.github.tbgardner.fitness.backend.codecatcher.CodeCatcherHandler`.
 * Cognito expects no response from a custom email-sender trigger, so nothing is written to [OutputStream].
 */
class CodeCatcherHandler(private val catcher: () -> CodeCatcher) : RequestStreamHandler {
    constructor() : this({ defaultCatcher })

    override fun handleRequest(input: InputStream, output: OutputStream, context: Context) {
        catcher().handle(input.readBytes().decodeToString()) { context.logger.log(it + "\n") }
    }

    private companion object {
        val defaultCatcher: CodeCatcher by lazy {
            DynamoDbClient.create().let { client ->
                CodeCatcher(
                    decrypter = KmsCodeDecrypter(requireEnv(ENV_CODE_KEY_ARN)),
                    store = DynamoDbCodeStore(client, requireEnv(ENV_CODE_TABLE_NAME)),
                    clock = Clock.systemUTC(),
                    signUps = DynamoDbSignUpCounter(client, requireEnv(ENV_CODE_TABLE_NAME)),
                )
            }
        }

        fun requireEnv(name: String): String = checkNotNull(System.getenv(name)) { "environment variable $name is not set" }
    }
}

/** Decrypts a code with the AWS Encryption SDK and the code key (DES-001 §10), as Cognito's custom sender triggers require. */
class KmsCodeDecrypter(keyArn: String) : CodeDecrypter {
    private val crypto = AwsCrypto.builder().withCommitmentPolicy(CommitmentPolicy.RequireEncryptAllowDecrypt).build()
    private val keyProvider = KmsMasterKeyProvider.builder().buildStrict(keyArn)

    override fun decrypt(encryptedCode: String): String =
        crypto.decryptData(keyProvider, Base64.getDecoder().decode(encryptedCode)).result.decodeToString()
}

/**
 * Writes codes to the code table with PutItem only: the trigger can only write to the table (DES-001 §9, §10).
 * Attributes: `PK` (lower-cased email), `SK` (`VERIFY#<utcInstant>` or `RESET#<utcInstant>`), `code`, `triggerSource` and
 * `expiresAt` (epoch seconds, the table's TTL attribute).
 */
class DynamoDbCodeStore(private val client: DynamoDbClient, private val tableName: String) : CodeStore {
    override fun put(code: CaughtCode) {
        client.putItem { request ->
            request.tableName(tableName).item(itemOf(code))
        }
    }

    companion object {
        fun itemOf(code: CaughtCode): Map<String, AttributeValue> = mapOf(
            "PK" to AttributeValue.fromS(code.email),
            "SK" to AttributeValue.fromS(code.sortKey),
            "code" to AttributeValue.fromS(code.code),
            "triggerSource" to AttributeValue.fromS(code.triggerSource),
            "expiresAt" to AttributeValue.fromN(code.expiresAt.epochSecond.toString()),
        )
    }
}

/**
 * FLC-047: the month's sign-up count in the code table, one item per month: `PK` = `SIGNUPS`, `SK` = `yyyy-MM` (UTC), `count`
 * (a number) and `expiresAt` (the table's TTL attribute). UpdateItem with ADD, so concurrent sign-ups are all counted. An email
 * never equals `SIGNUPS` (it holds an @), so the item can't meet a code.
 */
class DynamoDbSignUpCounter(private val client: DynamoDbClient, private val tableName: String) : SignUpCounter {
    override fun count(month: String, expiresAt: java.time.Instant) {
        client.updateItem { request ->
            request.tableName(tableName)
                .key(mapOf("PK" to AttributeValue.fromS(SIGN_UPS_PARTITION), "SK" to AttributeValue.fromS(month)))
                .updateExpression("ADD #count :one SET #expiresAt = :expiresAt")
                .expressionAttributeNames(mapOf("#count" to "count", "#expiresAt" to "expiresAt"))
                .expressionAttributeValues(
                    mapOf(":one" to AttributeValue.fromN("1"), ":expiresAt" to AttributeValue.fromN(expiresAt.epochSecond.toString())),
                )
        }
    }

    companion object {
        /** The partition of the monthly sign-up counts. */
        const val SIGN_UPS_PARTITION = "SIGNUPS"
    }
}
