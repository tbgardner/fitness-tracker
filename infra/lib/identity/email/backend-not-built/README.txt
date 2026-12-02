Stand-in Lambda package, used by the CDK app only when backend/build/libs/backend-lambda.zip does not exist.
That is the case in the pull-request pipeline's CDK job, which synthesises the app without building the backend.
The deploy jobs always have the real package (./gradlew :backend:build in the deploy workflow's build job).
A function deployed with this stand-in fails on every invocation. See backend-code.ts.
