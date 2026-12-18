package ma.inpt.eventhub.contracts;

import java.util.List;

/**
 * Message type names, schema versions and broker topology constants shared by all services.
 * Every constant in {@link #ALL} has a matching JSON schema at {@code /schemas/<name>.json}.
 */
public final class MessageTypes {

    public static final String EVENT_PUBLISHED = "EventPublished";
    public static final String EVENT_CANCELLED = "EventCancelled";
    public static final String REQUEST_PAYMENT = "RequestPayment";
    public static final String PAYMENT_COMPLETED = "PaymentCompleted";
    public static final String PAYMENT_DECLINED = "PaymentDeclined";
    public static final String PAYMENT_UNAVAILABLE = "PaymentUnavailable";
    public static final String REQUEST_REFUND = "RequestRefund";
    public static final String REFUND_COMPLETED = "RefundCompleted";
    public static final String TICKETS_ISSUED = "TicketsIssued";
    public static final String REMINDER_DUE = "ReminderDue";

    public static final List<String> ALL = List.of(
            EVENT_PUBLISHED, EVENT_CANCELLED,
            REQUEST_PAYMENT, PAYMENT_COMPLETED, PAYMENT_DECLINED, PAYMENT_UNAVAILABLE,
            REQUEST_REFUND, REFUND_COMPLETED,
            TICKETS_ISSUED, REMINDER_DUE);

    /** Current version of every schema (the {@code schemaVersion} envelope field). */
    public static final int SCHEMA_VERSION = 1;

    /** Topic exchange the catalog outbox publishes to. */
    public static final String EVENTS_EXCHANGE = "eventhub.events";
    /** Topic exchange for cross-service integration; bound to {@link #EVENTS_EXCHANGE} with {@code #}. */
    public static final String INTEGRATION_EXCHANGE = "eventhub.integration";

    public static final String ROUTING_EVENT_PUBLISHED = "event.published";
    public static final String ROUTING_EVENT_CANCELLED = "event.cancelled";

    private MessageTypes() {
    }

    /** Classpath location of the JSON schema for a message type. */
    public static String schemaPath(String messageType) {
        return "/schemas/" + messageType + ".json";
    }
}
