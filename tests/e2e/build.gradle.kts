import org.springframework.boot.gradle.tasks.bundling.BootJar
import java.time.Duration

// End-to-end tests of the transfer saga, the notifications, the statement and identity: accounts, transfers, notification,
// statement and customer run as real processes (java -jar of the boot jars), with PostgreSQL, Redis, LocalStack, DynamoDB
// Local and the mock-oauth2-server (the local token issuer) in Testcontainers. Everything lives in the integrationTest source set.
plugins {
    id("digitalbanking.integration-test")
}

dependencies {
    integrationTestImplementation(project(":libs:testing-localstack"))
    integrationTestImplementation(platform(libs.spring.boot.bom))
    integrationTestImplementation(libs.testcontainers.postgresql)
    integrationTestImplementation(libs.testcontainers.junit.jupiter)
    integrationTestImplementation(libs.postgresql)
    integrationTestImplementation("tools.jackson.core:jackson-databind")
    // Backend for the SLF4J output of Testcontainers, so a container that does not start leaves its log in the report.
    integrationTestRuntimeOnly("ch.qos.logback:logback-classic")
}

// The jars and the init scripts reach the tests as system properties. The jars come from the output of each service's
// `bootJar` task (never a fixed file name), and are task inputs along with the scripts (by relative path), so a change
// in either service reruns the tests and the clone path stays out of the cache key.
abstract class EndToEndInputs : CommandLineArgumentProvider {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val accountsJar: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val transfersJar: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val notificationJar: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val statementJar: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val customerJar: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val oauthConfig: RegularFileProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val postgresInitDir: DirectoryProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val localStackInitDir: DirectoryProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val dynamoDbInitDir: DirectoryProperty

    @get:Internal
    abstract val logDir: DirectoryProperty

    override fun asArguments() =
        listOf(
            "-De2e.accounts-jar=${accountsJar.get().asFile.absolutePath}",
            "-De2e.transfers-jar=${transfersJar.get().asFile.absolutePath}",
            "-De2e.notification-jar=${notificationJar.get().asFile.absolutePath}",
            "-De2e.statement-jar=${statementJar.get().asFile.absolutePath}",
            "-De2e.customer-jar=${customerJar.get().asFile.absolutePath}",
            "-De2e.oauth-config=${oauthConfig.get().asFile.absolutePath}",
            "-De2e.postgres-init-dir=${postgresInitDir.get().asFile.absolutePath}",
            "-De2e.localstack-init-dir=${localStackInitDir.get().asFile.absolutePath}",
            "-De2e.dynamodb-init-dir=${dynamoDbInitDir.get().asFile.absolutePath}",
            "-De2e.log-dir=${logDir.get().asFile.absolutePath}",
        )
}

// The service projects must be configured before their bootJar tasks can be looked up.
evaluationDependsOn(":services:accounts:bootstrap")
evaluationDependsOn(":services:transfers:bootstrap")
evaluationDependsOn(":services:notification:bootstrap")
evaluationDependsOn(":services:statement:bootstrap")
evaluationDependsOn(":services:customer:bootstrap")

val accountsBootJar = project(":services:accounts:bootstrap").tasks.named<BootJar>("bootJar")
val transfersBootJar = project(":services:transfers:bootstrap").tasks.named<BootJar>("bootJar")
val notificationBootJar = project(":services:notification:bootstrap").tasks.named<BootJar>("bootJar")
val statementBootJar = project(":services:statement:bootstrap").tasks.named<BootJar>("bootJar")
val customerBootJar = project(":services:customer:bootstrap").tasks.named<BootJar>("bootJar")

tasks.named<Test>("integrationTest") {
    // Each class starts its own environment (LocalStack, PostgreSQL, Redis, DynamoDB Local, the token mock and five
    // service processes): measured 14 min on an idle Mac (2026-11-30; the saga class alone 4 min 13 s) and over 20 min
    // when other builds share the machine. 30 min is about twice the idle time, so a stuck process still never hangs
    // the build (the CI job allows 45 min, with the five jars).
    timeout = Duration.ofMinutes(30)
    jvmArgumentProviders.add(
        objects.newInstance<EndToEndInputs>().apply {
            val root = rootProject.layout.projectDirectory
            accountsJar.set(accountsBootJar.flatMap { it.archiveFile })
            transfersJar.set(transfersBootJar.flatMap { it.archiveFile })
            notificationJar.set(notificationBootJar.flatMap { it.archiveFile })
            statementJar.set(statementBootJar.flatMap { it.archiveFile })
            customerJar.set(customerBootJar.flatMap { it.archiveFile })
            oauthConfig.set(root.file("infra/local/auth/mock-oauth2-config.json"))
            postgresInitDir.set(root.dir("infra/local/postgres/init"))
            localStackInitDir.set(root.dir("infra/local/localstack/init/ready.d"))
            dynamoDbInitDir.set(root.dir("infra/local/dynamodb/init"))
            logDir.set(layout.buildDirectory.dir("e2e-logs"))
        },
    )
}
