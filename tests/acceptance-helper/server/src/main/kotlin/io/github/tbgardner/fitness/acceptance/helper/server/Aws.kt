package io.github.tbgardner.fitness.acceptance.helper.server

import io.github.tbgardner.fitness.acceptance.helper.AccountStatus
import io.github.tbgardner.fitness.acceptance.helper.CodeKind
import io.github.tbgardner.fitness.acceptance.helper.StoredCode
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserNotFoundException
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserStatusType
import software.amazon.awssdk.services.dynamodb.DynamoDbClient
import software.amazon.awssdk.services.dynamodb.model.AttributeValue

/**
 * The newest code of an email and kind with one descending query (DES-001 §10): PK = the lower-cased email, SK begins with
 * `VERIFY#` or `RESET#` followed by the UTC instant the code was stored. A strongly consistent read, so a code stored just before
 * is found.
 */
class DynamoDbCodeStore(private val dynamoDb: DynamoDbClient, private val tableName: String) : CodeStore {
    override fun newestCode(lowerCasedEmail: String, kind: CodeKind): StoredCode? {
        val prefix = "${kind.name}#"
        val item =
            dynamoDb.query {
                it.tableName(tableName)
                    .keyConditionExpression("PK = :pk AND begins_with(SK, :kind)")
                    .expressionAttributeValues(
                        mapOf(":pk" to AttributeValue.fromS(lowerCasedEmail), ":kind" to AttributeValue.fromS(prefix)),
                    )
                    .scanIndexForward(false)
                    .consistentRead(true)
                    .limit(1)
            }.items().firstOrNull() ?: return null
        val code = item["code"]?.s() ?: return null
        return StoredCode(code, item.getValue("SK").s().removePrefix(prefix))
    }
}

/** AdminGetUser and AdminDeleteUser on the dev user pool; the email is the username (D-7: email as username). */
class CognitoUserPoolAdmin(private val cognito: CognitoIdentityProviderClient, private val userPoolId: String) : UserPoolAdmin {
    override fun status(email: String): AccountStatus = try {
        when (cognito.adminGetUser { it.userPoolId(userPoolId).username(email) }.userStatus()) {
            UserStatusType.UNCONFIRMED -> AccountStatus.PENDING
            UserStatusType.CONFIRMED -> AccountStatus.VERIFIED
            else -> AccountStatus.OTHER
        }
    } catch (_: UserNotFoundException) {
        AccountStatus.NONE
    }

    override fun delete(email: String): Boolean = try {
        cognito.adminDeleteUser { it.userPoolId(userPoolId).username(email) }
        true
    } catch (_: UserNotFoundException) {
        false
    }
}
