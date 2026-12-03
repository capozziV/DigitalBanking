package io.github.capozziv.digitalbanking.customer.bootstrap

import io.awspring.cloud.autoconfigure.core.AwsAutoConfiguration
import io.awspring.cloud.autoconfigure.core.CredentialsProviderAutoConfiguration
import io.awspring.cloud.autoconfigure.core.RegionProviderAutoConfiguration
import io.awspring.cloud.autoconfigure.sqs.SqsAutoConfiguration
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.boot.autoconfigure.AutoConfigurations
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.core.env.StandardEnvironment
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.sqs.SqsAsyncClient
import java.net.URI

/**
 * The SQS client built from `application.yml` uses the endpoint and region of the outbox relay (`customer.aws.*`):
 * LocalStack with static test credentials by default, the real AWS with the default chain when the endpoint is blank.
 */
class AwsClientConfigurationTest {
    private val runner =
        ApplicationContextRunner()
            // Without the system environment, a shell with infra/local/.env loaded cannot change the application.yml defaults.
            .withInitializer { it.environment.propertySources.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME) }
            .withInitializer(ConfigDataApplicationContextInitializer())
            .withUserConfiguration(AwsCredentialsConfiguration::class.java)
            .withPropertyValues("customer.outbox.relay-enabled=false")
            .withConfiguration(
                AutoConfigurations.of(
                    AwsAutoConfiguration::class.java,
                    RegionProviderAutoConfiguration::class.java,
                    CredentialsProviderAutoConfiguration::class.java,
                    SqsAutoConfiguration::class.java,
                ),
            )

    @Test
    fun `by default the client targets LocalStack, like the relay, with static test credentials`() {
        runner.run { context ->
            val client = context.getBean(SqsAsyncClient::class.java).serviceClientConfiguration()
            assertThat(client.endpointOverride()).contains(URI.create("http://localhost:4566"))
            assertThat(client.region()).isEqualTo(Region.US_EAST_1)
            val credentials = context.getBean(AwsCredentialsProvider::class.java)
            assertThat(credentials).isInstanceOf(StaticCredentialsProvider::class.java)
            assertThat(credentials.resolveCredentials().accessKeyId()).isEqualTo("test")
        }
    }

    @Test
    fun `the endpoint and the region of the relay move the client too`() {
        runner.withPropertyValues("customer.aws.endpoint=http://127.0.0.1:4599", "customer.aws.region=sa-east-1").run { context ->
            val client = context.getBean(SqsAsyncClient::class.java).serviceClientConfiguration()
            assertThat(client.endpointOverride()).contains(URI.create("http://127.0.0.1:4599"))
            assertThat(client.region()).isEqualTo(Region.SA_EAST_1)
        }
    }

    @Test
    fun `a blank endpoint means the real AWS with the default credential chain`() {
        runner.withPropertyValues("customer.aws.endpoint=").run { context ->
            assertThat(context.getBean(SqsAsyncClient::class.java).serviceClientConfiguration().endpointOverride()).isEmpty
            assertThat(context.getBean(AwsCredentialsProvider::class.java)).isInstanceOf(DefaultCredentialsProvider::class.java)
        }
    }

    @Test
    fun `with the relay on this configuration backs off and leaves the single provider to the relay`() {
        runner.withPropertyValues("customer.outbox.relay-enabled=true").run { context ->
            assertThat(context).doesNotHaveBean(AwsCredentialsConfiguration::class.java)
        }
    }
}
