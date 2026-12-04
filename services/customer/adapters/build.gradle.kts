plugins {
    id("digitalbanking.spring-module")
    id("digitalbanking.contract-consumer")
}

dependencies {
    implementation(project(":services:customer:application"))
    implementation(project(":services:customer:domain"))
    implementation(project(":libs:outbox"))
    implementation(project(":libs:security"))
    implementation(project(":libs:observabilidade"))

    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-jackson")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("tools.jackson.module:jackson-module-kotlin")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation(libs.flyway.postgresql)
    implementation(libs.springdoc.openapi.starter.webmvc.ui)
    implementation(libs.postgresql) // PSQLException names the violated constraint (JdbcContactRepository)

    // The project's AWS SDK BOM sits next to the Spring Cloud AWS one so its (newer) SDK version wins.
    implementation(platform(libs.spring.cloud.aws.bom))
    implementation(platform(libs.aws.sdk.bom))
    implementation(libs.spring.cloud.aws.starter.sqs)
    // The contact suggestions live in a sorted set per customer (RedisRecentCounterpartStore).
    implementation("org.springframework.boot:spring-boot-starter-data-redis")
    implementation("io.micrometer:micrometer-core")

    // EventContractsTest delivers the messages of the contracts of accounts and transfers to the listener.
    contractStubs(project(":services:accounts:bootstrap"))
    contractStubs(project(":services:transfers:bootstrap"))
}
