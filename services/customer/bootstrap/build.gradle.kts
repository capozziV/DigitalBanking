plugins {
    id("digitalbanking.spring-boot-app")
    id("digitalbanking.contract-producer")
}

dependencies {
    implementation(project(":services:customer:adapters"))
    implementation(project(":services:customer:application"))
    implementation(project(":services:customer:domain"))
    implementation(project(":libs:outbox"))
    implementation(project(":libs:outbox-relay"))
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-data-redis")

    // The project's AWS SDK BOM sits next to the Spring Cloud AWS one so its (newer) SDK version wins.
    implementation(platform(libs.spring.cloud.aws.bom))
    implementation(platform(libs.aws.sdk.bom))
    implementation(libs.spring.cloud.aws.starter.sqs)

    testImplementation(project(":libs:testing-architecture"))
    testImplementation("org.springframework.boot:spring-boot-starter-test")

    integrationTestImplementation(testFixtures(project(":libs:outbox")))
    integrationTestImplementation(project(":libs:testing-localstack"))
    integrationTestImplementation(project(":libs:testing-security"))
    integrationTestImplementation(project(":libs:testing-redis"))
    integrationTestImplementation(project(":libs:security-caller")) // Caller, to run use cases directly in the concurrency tests
    integrationTestImplementation("org.springframework.boot:spring-boot-starter-webmvc")
    integrationTestImplementation("org.springframework.boot:spring-boot-starter-jdbc")
    integrationTestImplementation("org.awaitility:awaitility") // version managed by the Spring Boot BOM
    integrationTestImplementation("org.flywaydb:flyway-core") // the migration test runs Flyway up to a version; Boot BOM version
    integrationTestImplementation(libs.flyway.postgresql)
    integrationTestImplementation(libs.testcontainers.postgresql)
    integrationTestImplementation(libs.testcontainers.junit.jupiter)
    // AccountEventsIntegrationTest: tracing on in the test context and the consumer spans read from memory.
    integrationTestImplementation("org.springframework.boot:spring-boot-starter-opentelemetry-test")
    integrationTestImplementation("io.opentelemetry:opentelemetry-sdk-testing")
}

// OutboxRelayIntegrationTest runs LocalStack with the topic script of this service only; AccountEventsIntegrationTest with
// the topics of accounts and transfers and the queue script of this service. The directory is a
// relative-path input, so the absolute path of the clone does not enter the build cache key.
abstract class LocalStackInitScripts : CommandLineArgumentProvider {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val directory: DirectoryProperty

    override fun asArguments() = listOf("-Dcustomer.localstack.init-dir=${directory.get().asFile.absolutePath}")
}

tasks.named<Test>("integrationTest") {
    jvmArgumentProviders.add(
        objects.newInstance<LocalStackInitScripts>().apply {
            directory.set(rootProject.layout.projectDirectory.dir("infra/local/localstack/init/ready.d"))
        },
    )
}
