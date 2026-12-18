package ma.inpt.eventhub.booking.infrastructure.system;

import org.slf4j.MDC;
import org.springframework.stereotype.Component;

import ma.inpt.eventhub.booking.application.port.TraceContextPort;

/**
 * Builds a W3C {@code traceparent} from the trace/span ids the OpenTelemetry Java agent places
 * in the SLF4J MDC. Returns {@code null} when no span is active.
 */
@Component
public class MdcTraceContext implements TraceContextPort {

    @Override
    public String currentTraceparent() {
        String traceId = MDC.get("trace_id");
        String spanId = MDC.get("span_id");
        if (traceId == null || spanId == null) {
            return null;
        }
        return "00-" + traceId + "-" + spanId + "-01";
    }
}
