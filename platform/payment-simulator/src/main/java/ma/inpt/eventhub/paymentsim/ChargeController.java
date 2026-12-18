package ma.inpt.eventhub.paymentsim;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ChargeController {

    public record ChargeRequest(String orderId, long amountCents, String currency, String idempotencyKey) {}

    public record ChargeResponse(String status, String providerRef) {}

    public record ModeRequest(String mode) {}

    private final AtomicReference<String> mode;
    private final long timeoutMs;
    private final Map<String, ChargeResponse> processed = new ConcurrentHashMap<>();

    public ChargeController(
            @Value("${PAYMENT_MODE:success}") String initialMode,
            @Value("${PAYMENT_TIMEOUT_MS:30000}") long timeoutMs) {
        this.mode = new AtomicReference<>(normalize(initialMode));
        this.timeoutMs = timeoutMs;
    }

    @PostMapping("/charges")
    public ResponseEntity<ChargeResponse> charge(@RequestBody ChargeRequest request) throws InterruptedException {
        String key = request.idempotencyKey();
        if (key != null) {
            ChargeResponse existing = processed.get(key);
            if (existing != null) {
                return ResponseEntity.ok(existing);
            }
        }

        String current = mode.get();
        if ("timeout".equals(current)) {
            // Sleep longer than the client timeout so Resilience4j times out first.
            Thread.sleep(Math.max(timeoutMs * 5, 10_000L));
            return ResponseEntity.status(HttpStatus.GATEWAY_TIMEOUT)
                    .body(new ChargeResponse("TIMEOUT", null));
        }

        String status = "decline".equals(current) ? "DECLINED" : "COMPLETED";
        if (key == null) {
            return ResponseEntity.ok(new ChargeResponse(status, newRef()));
        }
        // computeIfAbsent guarantees a single "debit" per idempotency key
        ChargeResponse result = processed.computeIfAbsent(key, k -> new ChargeResponse(status, newRef()));
        return ResponseEntity.ok(result);
    }

    @PostMapping("/refunds")
    public ResponseEntity<ChargeResponse> refund(@RequestBody ChargeRequest request) {
        String key = request.idempotencyKey() == null ? null : "refund:" + request.idempotencyKey();
        if (key != null) {
            ChargeResponse existing = processed.get(key);
            if (existing != null) {
                return ResponseEntity.ok(existing);
            }
            ChargeResponse result = processed.computeIfAbsent(key, k -> new ChargeResponse("COMPLETED", newRef()));
            return ResponseEntity.ok(result);
        }
        return ResponseEntity.ok(new ChargeResponse("COMPLETED", newRef()));
    }

    @GetMapping("/health")
    public String health() {
        return "OK";
    }

    @PostMapping("/admin/mode")
    public ResponseEntity<Map<String, String>> setMode(@RequestBody ModeRequest request) {
        String m = normalize(request.mode());
        if (!m.equals("success") && !m.equals("decline") && !m.equals("timeout")) {
            return ResponseEntity.badRequest().body(Map.of("error", "mode must be success|decline|timeout"));
        }
        mode.set(m);
        return ResponseEntity.ok(Map.of("mode", m));
    }

    @GetMapping("/admin/mode")
    public Map<String, String> getMode() {
        return Map.of("mode", mode.get());
    }

    private static String normalize(String m) {
        return m == null ? "success" : m.trim().toLowerCase();
    }

    private static String newRef() {
        return "SIM-" + UUID.randomUUID();
    }
}
