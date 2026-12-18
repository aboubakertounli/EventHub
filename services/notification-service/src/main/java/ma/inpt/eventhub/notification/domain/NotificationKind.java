package ma.inpt.eventhub.notification.domain;

/** What triggered the notification; also selects the provider template. */
public enum NotificationKind {
    TICKETS_ISSUED("tickets-issued"),
    EVENT_REMINDER("event-reminder"),
    EVENT_CANCELLED("event-cancelled");

    private final String template;

    NotificationKind(String template) {
        this.template = template;
    }

    public String template() {
        return template;
    }
}