package io.github.capozziv.digitalbanking.observability

import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass
import org.springframework.context.annotation.Bean

/**
 * Registers, in services that consume SQS, [CorrelationIdSqsMessageInterceptor] (Spring Cloud AWS adds every
 * `MessageInterceptor` bean to its default listener container factory) and [SqsProcessObservationConvention], the
 * convention of the consumer span that the same factory picks up with Spring Boot's `ObservationRegistry`.
 */
@AutoConfiguration
@ConditionalOnClass(name = ["io.awspring.cloud.sqs.listener.interceptor.MessageInterceptor"])
class SqsCorrelationIdAutoConfiguration {
    @Bean
    fun correlationIdSqsMessageInterceptor(): CorrelationIdSqsMessageInterceptor = CorrelationIdSqsMessageInterceptor()

    @Bean
    fun sqsProcessObservationConvention(): SqsProcessObservationConvention = SqsProcessObservationConvention()
}
