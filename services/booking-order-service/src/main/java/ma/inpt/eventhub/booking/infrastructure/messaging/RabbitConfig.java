package ma.inpt.eventhub.booking.infrastructure.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Declares the integration exchange, booking consumer queues and their bindings. */
@Configuration
public class RabbitConfig {

    public static final String EXCHANGE = "eventhub.integration";

    // Inbound routing keys
    public static final String RK_EVENT_PUBLISHED = "event.published";
    public static final String RK_EVENT_CANCELLED = "event.cancelled";
    public static final String RK_PAYMENT_COMPLETED = "payment.completed";
    public static final String RK_PAYMENT_DECLINED = "payment.declined";
    public static final String RK_PAYMENT_UNAVAILABLE = "payment.unavailable";
    public static final String RK_REFUND_COMPLETED = "refund.completed";

    // Queue names
    public static final String Q_EVENT_PUBLISHED = "booking.event.published";
    public static final String Q_EVENT_CANCELLED = "booking.event.cancelled";
    public static final String Q_PAYMENT_COMPLETED = "booking.payment.completed";
    public static final String Q_PAYMENT_DECLINED = "booking.payment.declined";
    public static final String Q_PAYMENT_UNAVAILABLE = "booking.payment.unavailable";
    public static final String Q_REFUND_COMPLETED = "booking.refund.completed";

    @Bean
    public TopicExchange integrationExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    private static Queue durable(String name) {
        return QueueBuilder.durable(name).build();
    }

    @Bean
    public Queue eventPublishedQueue() {
        return durable(Q_EVENT_PUBLISHED);
    }

    @Bean
    public Queue eventCancelledQueue() {
        return durable(Q_EVENT_CANCELLED);
    }

    @Bean
    public Queue paymentCompletedQueue() {
        return durable(Q_PAYMENT_COMPLETED);
    }

    @Bean
    public Queue paymentDeclinedQueue() {
        return durable(Q_PAYMENT_DECLINED);
    }

    @Bean
    public Queue paymentUnavailableQueue() {
        return durable(Q_PAYMENT_UNAVAILABLE);
    }

    @Bean
    public Queue refundCompletedQueue() {
        return durable(Q_REFUND_COMPLETED);
    }

    @Bean
    public Binding bindEventPublished() {
        return BindingBuilder.bind(eventPublishedQueue()).to(integrationExchange())
                .with(RK_EVENT_PUBLISHED);
    }

    @Bean
    public Binding bindEventCancelled() {
        return BindingBuilder.bind(eventCancelledQueue()).to(integrationExchange())
                .with(RK_EVENT_CANCELLED);
    }

    @Bean
    public Binding bindPaymentCompleted() {
        return BindingBuilder.bind(paymentCompletedQueue()).to(integrationExchange())
                .with(RK_PAYMENT_COMPLETED);
    }

    @Bean
    public Binding bindPaymentDeclined() {
        return BindingBuilder.bind(paymentDeclinedQueue()).to(integrationExchange())
                .with(RK_PAYMENT_DECLINED);
    }

    @Bean
    public Binding bindPaymentUnavailable() {
        return BindingBuilder.bind(paymentUnavailableQueue()).to(integrationExchange())
                .with(RK_PAYMENT_UNAVAILABLE);
    }

    @Bean
    public Binding bindRefundCompleted() {
        return BindingBuilder.bind(refundCompletedQueue()).to(integrationExchange())
                .with(RK_REFUND_COMPLETED);
    }
}
