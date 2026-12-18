package ma.inpt.eventhub.gateway;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Minimal traced endpoint for the OpenTelemetry / Jaeger hello path. */
@RestController
public class HelloController {

    @GetMapping("/hello")
    public Map<String, String> hello() {
        return Map.of("service", "gateway", "status", "ok");
    }
}
