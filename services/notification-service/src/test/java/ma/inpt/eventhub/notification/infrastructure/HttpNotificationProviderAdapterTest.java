package ma.inpt.eventhub.notification.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import ma.inpt.eventhub.notification.application.port.out.NotificationProviderPort.Message;
import ma.inpt.eventhub.notification.application.port.out.NotificationProviderPort.SendResult;
import ma.inpt.eventhub.notification.infrastructure.provider.HttpNotificationProviderAdapter;
import ma.inpt.eventhub.notification.infrastructure.provider.NotificationProviderProperties;

class HttpNotificationProviderAdapterTest {

    private static final Message MESSAGE = new Message("alice", "tickets-issued", "n-1", Map.of("orderId", "o1"));

    private HttpServer server;

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    private HttpNotificationProviderAdapter start(Consumer<HttpExchange> handler, int timeoutMs) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try {
                handler.accept(exchange);
            } finally {
                exchange.close();
            }
        });
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        return new HttpNotificationProviderAdapter(new NotificationProviderProperties(
                "http://127.0.0.1:" + server.getAddress().getPort(), 500, timeoutMs));
    }

    private static void reply(HttpExchange ex, int status, String body) {
        try {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(status, bytes.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(bytes);
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    void successfulSendPostsTheMessageContract() throws Exception {
        AtomicReference<String> body = new AtomicReference<>();
        HttpNotificationProviderAdapter adapter = start(ex -> {
            try {
                body.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
            assertThat(ex.getRequestURI().getPath()).isEqualTo("/messages");
            reply(ex, 200, "{\"status\":\"SENT\",\"id\":\"x\"}");
        }, 1000);

        assertThat(adapter.send(MESSAGE)).isInstanceOf(SendResult.Sent.class);
        assertThat(body.get()).contains("\"to\":\"alice\"", "\"template\":\"tickets-issued\"",
                "\"idempotencyKey\":\"n-1\"", "\"orderId\":\"o1\"");
    }

    @Test
    void serviceUnavailableIsRetryable() throws Exception {
        HttpNotificationProviderAdapter adapter = start(ex -> reply(ex, 503, "{\"error\":\"down\"}"), 1000);

        assertThat(adapter.send(MESSAGE)).isEqualTo(new SendResult.RetryableFailure("HTTP 503"));
    }

    @Test
    void clientErrorIsPermanent() throws Exception {
        HttpNotificationProviderAdapter adapter = start(ex -> reply(ex, 400, "{}"), 1000);

        assertThat(adapter.send(MESSAGE)).isEqualTo(new SendResult.PermanentFailure("HTTP 400"));
    }

    @Test
    void timeoutIsRetryable() throws Exception {
        HttpNotificationProviderAdapter adapter = start(ex -> {
            try {
                Thread.sleep(600);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            reply(ex, 200, "{}");
        }, 150);

        assertThat(adapter.send(MESSAGE)).isInstanceOfSatisfying(SendResult.RetryableFailure.class,
                f -> assertThat(f.reason()).startsWith("PROVIDER_UNREACHABLE"));
    }

    @Test
    void connectionRefusedIsRetryable() {
        HttpNotificationProviderAdapter adapter = new HttpNotificationProviderAdapter(
                new NotificationProviderProperties("http://127.0.0.1:1", 300, 300));

        assertThat(adapter.send(MESSAGE)).isInstanceOf(SendResult.RetryableFailure.class);
    }
}