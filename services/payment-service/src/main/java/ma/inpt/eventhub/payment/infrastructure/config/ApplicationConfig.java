package ma.inpt.eventhub.payment.infrastructure.config;

import java.time.Clock;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.micrometer.tagged.TaggedCircuitBreakerMetrics;
import io.github.resilience4j.micrometer.tagged.TaggedRetryMetrics;
import io.github.resilience4j.retry.RetryRegistry;
import io.micrometer.core.instrument.MeterRegistry;
import ma.inpt.eventhub.payment.application.PaymentProcessingService;
import ma.inpt.eventhub.payment.application.port.out.OutboxPort;
import ma.inpt.eventhub.payment.application.port.out.PaymentAttemptRepository;
import ma.inpt.eventhub.payment.application.port.out.PaymentProviderPort;
import ma.inpt.eventhub.payment.application.port.out.ProcessedEventsPort;
import ma.inpt.eventhub.payment.application.port.out.UnitOfWork;
import ma.inpt.eventhub.payment.infrastructure.messaging.MessagingProperties;
import ma.inpt.eventhub.payment.infrastructure.messaging.OutboxProperties;
import ma.inpt.eventhub.payment.infrastructure.provider.HttpPaymentProviderAdapter;
import ma.inpt.eventhub.payment.infrastructure.provider.PaymentProviderProperties;

/** Wires the (framework free) application layer to its adapters. */
@Configuration
@EnableScheduling
@EnableConfigurationProperties({PaymentProviderProperties.class, MessagingProperties.class, OutboxProperties.class})
public class ApplicationConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    CircuitBreakerRegistry circuitBreakerRegistry(MeterRegistry meterRegistry) {
        CircuitBreakerRegistry registry = CircuitBreakerRegistry.ofDefaults();
        TaggedCircuitBreakerMetrics.ofCircuitBreakerRegistry(registry).bindTo(meterRegistry);
        return registry;
    }

    @Bean
    RetryRegistry retryRegistry(MeterRegistry meterRegistry) {
        RetryRegistry registry = RetryRegistry.ofDefaults();
        TaggedRetryMetrics.ofRetryRegistry(registry).bindTo(meterRegistry);
        return registry;
    }

    @Bean
    PaymentProviderPort paymentProviderPort(PaymentProviderProperties properties,
                                            CircuitBreakerRegistry circuitBreakers, RetryRegistry retries) {
        return new HttpPaymentProviderAdapter(properties, circuitBreakers, retries);
    }

    /** One bean serving both inbound ports (RequestPaymentUseCase and RequestRefundUseCase). */
    @Bean
    PaymentProcessingService paymentProcessingService(PaymentAttemptRepository attempts,
                                                      ProcessedEventsPort processedEvents, OutboxPort outbox,
                                                      PaymentProviderPort provider, UnitOfWork unitOfWork,
                                                      Clock clock) {
        return new PaymentProcessingService(attempts, processedEvents, outbox, provider, unitOfWork, clock);
    }
}
