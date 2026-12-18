package ma.inpt.eventhub.catalog.infrastructure.config;

import ma.inpt.eventhub.contracts.MessageTypes;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Broker topology owned by the catalog. The outbox relay publishes to {@code eventhub.events}; the shared
 * {@code eventhub.integration} topic exchange is bound to it with {@code #} so consumers may bind queues to either.
 */
@Configuration(proxyBeanMethods = false)
public class RabbitConfig {

    @Bean
    TopicExchange eventsExchange(OutboxProperties properties) {
        return ExchangeBuilder.topicExchange(properties.exchange()).durable(true).build();
    }

    @Bean
    TopicExchange integrationExchange() {
        return ExchangeBuilder.topicExchange(MessageTypes.INTEGRATION_EXCHANGE).durable(true).build();
    }

    @Bean
    Binding integrationBinding(OutboxProperties properties) {
        return new Binding(MessageTypes.INTEGRATION_EXCHANGE, Binding.DestinationType.EXCHANGE,
                properties.exchange(), "#", null);
    }
}