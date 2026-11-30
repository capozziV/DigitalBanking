plugins {
    id("digitalbanking.spring-module")
    id("digitalbanking.integration-test")
    `java-test-fixtures`
}

dependencies {
    api("org.springframework.boot:spring-boot-starter-jdbc")
    implementation(libs.java.uuid.generator)
    implementation("org.slf4j:slf4j-api")
    implementation("tools.jackson.core:jackson-databind")
    // The writer records the W3C traceparent of the current span (Context.current()); the API is a no-op without an SDK.
    implementation("io.opentelemetry:opentelemetry-api")

    // assertOutboxSchemaMatchesModel: services check their migrated outbox table against the model DDL.
    testFixturesImplementation(platform(libs.spring.boot.bom))
    testFixturesApi("org.springframework.boot:spring-boot-starter-jdbc")
    testFixturesApi(libs.assertj.core)

    integrationTestImplementation(testFixtures(project()))
    integrationTestImplementation(libs.testcontainers.postgresql)
    integrationTestImplementation(libs.testcontainers.junit.jupiter)
    integrationTestRuntimeOnly(libs.postgresql)
    integrationTestImplementation(platform(libs.spring.boot.bom))
    integrationTestImplementation("io.opentelemetry:opentelemetry-sdk-testing")
}
