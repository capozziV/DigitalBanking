plugins {
    id("digitalbanking.spring-boot-app")
    id("digitalbanking.contract-producer")
}

dependencies {
    implementation(project(":services:accounts:adapters"))
    implementation(project(":services:accounts:application"))
    implementation(project(":services:accounts:domain"))
    implementation(project(":libs:outbox"))
    implementation(project(":libs:outbox-relay"))
    implementation("org.springframework.boot:spring-boot-starter-actuator")

    testImplementation(project(":libs:testing-architecture"))
    testImplementation("org.springframework.boot:spring-boot-starter-test")

    integrationTestImplementation(testFixtures(project(":libs:outbox")))
    integrationTestImplementation(project(":libs:testing-localstack"))
    integrationTestImplementation(project(":libs:testing-security"))
    integrationTestImplementation("org.springframework.boot:spring-boot-starter-webmvc")
    integrationTestImplementation("org.springframework.boot:spring-boot-starter-jdbc")
    integrationTestImplementation("org.awaitility:awaitility") // version managed by the Spring Boot BOM
    integrationTestImplementation("org.flywaydb:flyway-core") // the backfill test runs Flyway up to a version; Boot BOM version
    integrationTestImplementation(libs.flyway.postgresql)
    integrationTestImplementation(libs.testcontainers.postgresql)
    integrationTestImplementation(libs.testcontainers.junit.jupiter)
    // WireMock with Jetty 12; the version comes from the Stubborn Contract BOM (wiremock-standalone is not used).
    integrationTestImplementation(platform(libs.stubborn.contract.bom))
    integrationTestImplementation("org.wiremock:wiremock-jetty12")
}

// OutboxRelayIntegrationTest runs LocalStack with the same init scripts as the local compose. The directory is a
// relative-path input, so the absolute path of the clone does not enter the build cache key.
abstract class LocalStackInitScripts : CommandLineArgumentProvider {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val directory: DirectoryProperty

    override fun asArguments() = listOf("-Daccounts.localstack.init-dir=${directory.get().asFile.absolutePath}")
}

tasks.named<Test>("integrationTest") {
    jvmArgumentProviders.add(
        objects.newInstance<LocalStackInitScripts>().apply {
            directory.set(rootProject.layout.projectDirectory.dir("infra/local/localstack/init/ready.d"))
        },
    )
}
