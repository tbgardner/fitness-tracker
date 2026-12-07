package io.github.tbgardner.fitness.backend.deletion

import software.amazon.awssdk.core.SdkBytes
import software.amazon.awssdk.services.lambda.LambdaClient
import software.amazon.awssdk.services.lambda.model.InvocationType
import software.amazon.awssdk.services.lambda.model.InvokeRequest

/** Starts the deletion function [functionName] with an asynchronous invocation, which Lambda queues and retries (DES-001 D-4). */
class LambdaDeletionStarter(private val client: LambdaClient, private val functionName: String) : DeletionStarter {
    override fun start(deletion: AccountDeletion) {
        client.invoke(
            InvokeRequest.builder()
                .functionName(functionName)
                .invocationType(InvocationType.EVENT)
                .payload(SdkBytes.fromUtf8String(deletion.toEvent()))
                .build(),
        )
    }
}
