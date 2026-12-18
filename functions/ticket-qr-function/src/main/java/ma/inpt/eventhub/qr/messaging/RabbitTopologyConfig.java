package ma.inpt.eventhub.qr.messaging;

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
 * RabbitMQ topology: durable topic exchange {@code eventhub.integration}, one durable queue bound to
 * {@code TicketsIssued}, a dead-letter queue and the listener retry policy.
 */
@Configuration
@EnableConfigurationProperties(MessagingProperties.class)
public class RabbitTopologyConfig {

    /** Routing keys TicketsIssued may arrive with (dotted convention, singular alias used by booking, bare type). */
    static final List<String> TICKETS_ISSUED_KEYS = List.of("tickets.issued", "ticket.issued",
            MessageTypes.TICKETS_ISSUED);

    @Bean
    TopicExchange integrationExchange(MessagingProperties props) {
        return new TopicExchange(props.exchange(), true, false);
    }

    @Bean
    DirectExchange deadLetterExchange(MessagingProperties props) {
        return new DirectExchange(props.deadLetterExchange(), true, false);
    }

    @Bean
    Queue ticketsIssuedQueue(MessagingProperties props) {
        return QueueBuilder.durable(props.queue())
                .withArguments(Map.of(
                        "x-dead-letter-exchange", props.deadLetterExchange(),
                        "x-dead-letter-routing-key", props.queue()))
                .build();
    }

    @Bean
    Queue ticketsIssuedDeadLetterQueue(MessagingProperties props) {
        return QueueBuilder.durable(props.queue() + ".dlq").build();
    }

    @Bean
    Binding deadLetterBinding(Queue ticketsIssuedDeadLetterQueue, DirectExchange deadLetterExchange,
                              MessagingProperties props) {
        return BindingBuilder.bind(ticketsIssuedDeadLetterQueue).to(deadLetterExchange).with(props.queue());
    }

    @Bean
    Declarables ticketsIssuedBindings(Queue ticketsIssuedQueue, TopicExchange integrationExchange) {
        List<Binding> bindings = new ArrayList<>();
        for (String key : TICKETS_ISSUED_KEYS) {
            bindings.add(BindingBuilder.bind(ticketsIssuedQueue).to(integrationExchange).with(key));
        }
        return new Declarables(bindings);
    }

    /**
     * Transient failures (object storage down...) are retried in-process with backoff, then the message is
     * rejected to the DLQ. Malformed messages skip the retries and go straight to the DLQ.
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