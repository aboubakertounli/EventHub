package ma.inpt.eventhub.notificationsim;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MessageController {

    public record MessageRequest(String to, String template, String idempotencyKey, Map<String, Object> payload) {}

    public record SentMessage(String id, String to, String template, String idempotencyKey,
                              Map<String, Object> payload, Instant sentAt) {}

    public record ModeRequest(String mode) {}

    private final AtomicReference<String> mode;
    private final Map<String, SentMessage> byKey = new ConcurrentHashMap<>();
    private final List<SentMessage> sent = new CopyOnWriteArrayList<>();

    public MessageController(@Value("${NOTIFICATION_MODE:success}") String initialMode) {
        this.mode = new AtomicReference<>(normalize(initialMode));
    }

    @PostMapping("/messages")
    public ResponseEntity<?> send(@RequestBody MessageRequest request) {
        if ("down".equals(mode.get())) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("error", "notification provider unavailable"));
        }
        String key = request.idempotencyKey();
        if (key != null) {
            SentMessage existing = byKey.get(key);
            if (existing != null) {
                return ResponseEntity.ok(Map.of("status", "SENT", "id", existing.id(), "duplicate", true));
            }
            SentMessage created = byKey.computeIfAbsent(key, k -> {
                SentMessage m = build(request);
                sent.add(m);
                return m;
            });
            return ResponseEntity.ok(Map.of("status", "SENT", "id", created.id()));
        }
        SentMessage m = build(request);
        sent.add(m);
        return ResponseEntity.ok(Map.of("status", "SENT", "id", m.id()));
    }

    @GetMapping("/sent")
    public List<SentMessage> sent() {
        return new ArrayList<>(sent);
    }

    @GetMapping("/health")
    public String health() {
        return "OK";
    }

    @PostMapping("/admin/mode")
    public ResponseEntity<Map<String, String>> setMode(@RequestBody ModeRequest request) {
        String m = normalize(request.mode());
        if (!m.equals("success") && !m.equals("down")) {
            return ResponseEntity.badRequest().body(Map.of("error", "mode must be success|down"));
        }
        mode.set(m);
        return ResponseEntity.ok(Map.of("mode", m));
    }

    @GetMapping("/admin/mode")
    public Map<String, String> getMode() {
        return Map.of("mode", mode.get());
    }

    private static SentMessage build(MessageRequest r) {
        return new SentMessage(java.util.UUID.randomUUID().toString(), r.to(), r.template(),
                r.idempotencyKey(), r.payload(), Instant.now());
    }

    private static String normalize(String m) {
        return m == null ? "success" : m.trim().toLowerCase();
    }
}
