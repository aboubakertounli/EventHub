package ma.inpt.eventhub.booking.application.port;

/** Supplies the current W3C {@code traceparent} for correlation, if available. */
public interface TraceContextPort {

    /** @return the current traceparent header value, or {@code null} if none is active */
    String currentTraceparent();
}
