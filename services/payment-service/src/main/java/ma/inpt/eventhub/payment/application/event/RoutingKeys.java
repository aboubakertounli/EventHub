package ma.inpt.eventhub.payment.application.event;

/**
 * Routing key convention on {@code eventhub.integration}: the message type split on its words, lower-cased and
 * dot separated ({@code PaymentCompleted -> payment.completed}, {@code EventCancelled -> event.cancelled}).
 */
public final class RoutingKeys {

    private RoutingKeys() {}

    public static String of(String messageType) {
        return messageType.replaceAll("([a-z0-9])([A-Z])", "$1.$2").toLowerCase();
    }
}