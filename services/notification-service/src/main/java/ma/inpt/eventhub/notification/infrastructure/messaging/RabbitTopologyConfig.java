package ma.inpt.eventhub.notification.infrastructure.messaging;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.config.RetryInterceptorBuilder;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.retry.RejectAndDontRequeueRecoverer;
import org.springframework.boot.autoconfigure.amqp.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.retry.policy.SimpleRetryPolicy;

import ma.inpt.eventhub.contracts.MessageTypes;

/**
 * RabbitMQ topology: durable topic exchange {@code eventhub.integration}, one durable queue bound to the three
 * consumed message types, a dead-letter queue and the listener retry policy.
 */
@Configuration
@EnableConfigurationProperties(MessagingProperties.class)
public class RabbitTopologyConfig {

    /** Routing keys each consumed message type may arrive with (dotted convention, legacy alias, bare type). */
    static final Map<String, List<String>> BINDING_KEYS = Map.of(
            MessageTypes.TICKETS_ISSUED, List.of("tickets.issued", "ticket.issued", MessageTypes.TICKETS_ISSUED),
            MessageTypes.REMINDER_DUE, List.of("reminder.due", MessageTypes.REMINDER_DUE),
            MessageTypes.EVENT_CANCELLED, List.of("event.cancelled", MessageTypes.EVENT_CANCELLED));

    @Bean
    TopicExchange integrationExchange(MessagingProperties props) {
        return new TopicExchange(props.exchange(), true, false);
    }

    @Bean
    DirectExchange deadLetterExchange(MessagingProperties props) {
        return new DirectExchange(props.deadLetterExchange(), true, false);
    }

    @Bean
    Queue notificationQueue(MessagingProperties props) {
        return QueueBuilder.durable(props.queue())
                .withArguments(Map.of(
                        "x-dead-letter-exchange", props.deadLetterExchange(),
                        "x-dead-letter-routing-key", props.queue()))
                .build();
    }

    @Bean
    Queue notificationDeadLetterQueue(MessagingProperties props) {
        return QueueBuilder.durable(props.queue() + ".dlq").build();
    }

    @Bean
    Binding deadLetterBinding(Queue notificationDeadLetterQueue, DirectExchange deadLetterExchange,
                              MessagingProperties props) {
        return BindingBuilder.bind(notificationDeadLetterQueue).to(deadLetterExchange).with(props.queue());
    }

    /**
     * Bindings for the three consumed message types. A queue bound several times by the same exchange still
     * receives a single copy of each message.
     */
    @Bean
    Declarables notificationBindings(Queue notificationQueue, TopicExchange integrationExchange) {
        List<Binding> bindings = new ArrayList<>();
        BINDING_KEYS.values().forEach(keys -> keys.forEach(key ->
                bindings.add(BindingBuilder.bind(notificationQueue).to(integrationExchange).with(key))));
        return new Declarables(bindings);
    }

    /**
     * Transient failures (database down...) are retried in-process with backoff, then the message is rejected to
     * the DLQ. Malformed messages ({@link MalformedMessageException}) skip the retries and go straight to the DLQ.
     */
    @Bean
    SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            SimpleRabbitListenerContainerFactoryConfigurer configurer, ConnectionFactory connectionFactory,
            MessagingProperties props) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        configurer.configure(factory, connectionFactory);
        factory.setDefaultRequeueRejected(false);
        // Everything is retried except poison messages; causes are inspected because the listener adapter wraps
        // exceptions in a ListenerExecutionFailedException.
        SimpleRetryPolicy policy = new SimpleRetryPolicy(props.listenerMaxAttempts(),
                Map.of(MalformedMessageException.class, false), true, true);
        factory.setAdviceChain(RetryInterceptorBuilder.stateless()
                .retryPolicy(policy)
                .backOffOptions(props.listenerInitialBackoffMs(), props.listenerBackoffMultiplier(),
                        props.listenerMaxBackoffMs())
                .recoverer(new RejectAndDontRequeueRecoverer())
                .build());
        return factory;
    }
}