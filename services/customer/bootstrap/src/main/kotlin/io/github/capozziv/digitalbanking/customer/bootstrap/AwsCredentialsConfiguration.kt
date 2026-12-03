package io.github.capozziv.digitalbanking.customer.bootstrap

import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider

/**
 * Credentials of the SQS client when the outbox relay is off (some tests). With the relay on, its own provider (same
 * rule, same `customer.aws.endpoint`) is the single [AwsCredentialsProvider] bean and serves SQS too: two beans of the
 * type would make Spring Cloud AWS fail. With an endpoint (LocalStack), static test credentials; without one (the real
 * AWS), the default chain. Replaces the provider of Spring Cloud AWS, which backs off when this bean exists.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty(name = ["customer.outbox.relay-enabled"], havingValue = false)
class AwsCredentialsConfiguration {
    @Bean
    fun awsCredentialsProvider(
        @Value("\${customer.aws.endpoint:}") endpoint: String,
    ): AwsCredentialsProvider =
        if (endpoint.isBlank()) {
            DefaultCredentialsProvider.builder().build()
        } else {
            StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test"))
        }
}
