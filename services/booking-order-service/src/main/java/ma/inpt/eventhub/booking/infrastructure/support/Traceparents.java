package ma.inpt.eventhub.booking.infrastructure.support;

import org.slf4j.MDC;

/**
 * Builds a W3C {@code traceparent} from the OpenTelemetry agent MDC keys, or {@code null} when no span
 * is active.
 */
public final class Traceparents {

    private Traceparents() {
    }

    public static String current() {
        String traceId = MDC.get("trace_id");
        String spanId = MDC.get("span_id");
        if (traceId == null || spanId == null) {
            return null;
        }
        return "00-" + traceId + "-" + spanId + "-01";
    }
}
