package ma.inpt.eventhub.payment.infrastructure.messaging;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.config.RetryInterceptorBuilder;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.retry.RejectAndDontRequeueRecoverer;
import org.springframework.boot.autoconfigure.amqp.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.retry.policy.SimpleRetryPolicy;

import ma.inpt.eventhub.contracts.MessageTypes;
import ma.inpt.eventhub.payment.application.event.RoutingKeys;

/**
 * RabbitMQ topology: durable topic exchange {@code eventhub.integration}, one durable request queue with a
 * dead-letter queue, and the listener retry policy.
 */
@Configuration
public class RabbitTopologyConfig {

    @Bean
    TopicExchange integrationExchange(MessagingProperties props) {
        return new TopicExchange(props.exchange(), true, false);
    }

    @Bean
    DirectExchange deadLetterExchange(MessagingProperties props) {
        return new DirectExchange(props.deadLetterExchange(), true, false);
    }

    @Bean
    Queue requestsQueue(MessagingProperties props) {
        return QueueBuilder.durable(props.queue())
                .withArguments(Map.of(
                        "x-dead-letter-exchange", props.deadLetterExchange(),
                        "x-dead-letter-routing-key", props.queue()))
                .build();
    }

    @Bean
    Queue requestsDeadLetterQueue(MessagingProperties props) {
        return QueueBuilder.durable(props.queue() + ".dlq").build();
    }

    @Bean
    Binding deadLetterBinding(Queue requestsDeadLetterQueue, DirectExchange deadLetterExchange,
                              MessagingProperties props) {
        return BindingBuilder.bind(requestsDeadLetterQueue).to(deadLetterExchange).with(props.queue());
    }

    /**
     * Bindings: the dotted routing key ({@code request.payment}) and, defensively, the bare message type.
     * A queue bound twice by the same exchange still receives a single copy of each message.
     */
    @Bean
    Declarables requestBindings(Queue requestsQueue, TopicExchange integrationExchange) {
        List<Binding> bindings = new ArrayList<>();
        for (String type : List.of(MessageTypes.REQUEST_PAYMENT, MessageTypes.REQUEST_REFUND)) {
            bindings.add(BindingBuilder.bind(requestsQueue).to(integrationExchange).with(RoutingKeys.of(type)));
            bindings.add(BindingBuilder.bind(requestsQueue).to(integrationExchange).with(type));
        }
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