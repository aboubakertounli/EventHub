package ma.inpt.eventhub.payment.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.RetryRegistry;
import ma.inpt.eventhub.payment.application.port.out.PaymentProviderPort.ChargeRequest;
import ma.inpt.eventhub.payment.application.port.out.PaymentProviderPort.RefundRequest;
import ma.inpt.eventhub.payment.application.port.out.ProviderOutcome;
import ma.inpt.eventhub.payment.infrastructure.provider.HttpPaymentProviderAdapter;
import ma.inpt.eventhub.payment.infrastructure.provider.PaymentProviderProperties;

class HttpPaymentProviderAdapterTest {

    private static final ChargeRequest CHARGE = new ChargeRequest("order-1", 5000, "MAD", "idem-1");

    private HttpServer server;
    private final AtomicInteger calls = new AtomicInteger();

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    private String start(BiConsumer<HttpExchange, Integer> handler) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try {
                handler.accept(exchange, calls.incrementAndGet());
            } finally {
                exchange.close();
            }
        });
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        server.start();
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private static void reply(HttpExchange ex, int status, String json) {
        try {
            byte[] body = json.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(status, body.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(body);
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private HttpPaymentProviderAdapter adapter(String url, int timeoutMs, int minimumCalls) {
        var props = new PaymentProviderProperties(url, timeoutMs, 500,
                new PaymentProviderProperties.Retry(3, 10, 2.0),
                new PaymentProviderProperties.CircuitBreaker(30, minimumCalls, 50, 20, 3));
        return new HttpPaymentProviderAdapter(props, CircuitBreakerRegistry.ofDefaults(), RetryRegistry.ofDefaults());
    }

    @Test
    void completedChargeIsMapped() throws Exception {
        String url = start((ex, n) -> reply(ex, 200, "{\"status\":\"COMPLETED\",\"providerRef\":\"SIM-1\"}"));

        ProviderOutcome outcome = adapter(url, 1000, 5).charge(CHARGE);

        assertThat(outcome).isEqualTo(new ProviderOutcome.Completed("SIM-1"));
        assertThat(calls).hasValue(1);
    }

    @Test
    void declinedChargeIsNotRetried() throws Exception {
        String url = start((ex, n) -> reply(ex, 200, "{\"status\":\"DECLINED\",\"providerRef\":\"SIM-1\"}"));

        ProviderOutcome outcome = adapter(url, 1000, 5).charge(CHARGE);

        assertThat(outcome).isInstanceOf(ProviderOutcome.Declined.class);
        assertThat(calls).hasValue(1);
    }

    @Test
    void serverErrorsAreRetriedThenSucceed() throws Exception {
        String url = start((ex, n) -> {
            if (n < 3) {
                reply(ex, 503, "{}");
            } else {
                reply(ex, 200, "{\"status\":\"COMPLETED\",\"providerRef\":\"SIM-2\"}");
            }
        });

        ProviderOutcome outcome = adapter(url, 1000, 5).charge(CHARGE);

        assertThat(outcome).isEqualTo(new ProviderOutcome.Completed("SIM-2"));
        assertThat(calls).hasValue(3);
    }

    @Test
    void persistentServerErrorsEndAsUnavailableAfterThreeAttempts() throws Exception {
        String url = start((ex, n) -> reply(ex, 500, "{}"));

        ProviderOutcome outcome = adapter(url, 1000, 50).charge(CHARGE);

        assertThat(outcome).isEqualTo(new ProviderOutcome.Unavailable("PROVIDER_ERROR"));
        assertThat(calls).hasValue(3);
    }

    @Test
    void timeoutsAreRetriedThenReportedAsUnavailable() throws Exception {
        String url = start((ex, n) -> {
            try {
                Thread.sleep(600);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            reply(ex, 200, "{\"status\":\"COMPLETED\",\"providerRef\":\"late\"}");
        });

        ProviderOutcome outcome = adapter(url, 150, 50).charge(CHARGE);

        assertThat(outcome).isEqualTo(new ProviderOutcome.Unavailable("PROVIDER_TIMEOUT"));
        assertThat(calls.get()).isEqualTo(3);
    }

    @Test
    void clientErrorsAreNotRetriedAndMapToDeclined() throws Exception {
        String url = start((ex, n) -> reply(ex, 400, "{}"));

        ProviderOutcome outcome = adapter(url, 1000, 5).charge(CHARGE);

        assertThat(outcome).isEqualTo(new ProviderOutcome.Declined("PROVIDER_REJECTED_400"));
        assertThat(calls).hasValue(1);
    }

    @Test
    void circuitOpensAfterRepeatedFailuresAndShortCircuitsCalls() throws Exception {
        String url = start((ex, n) -> reply(ex, 503, "{}"));
        HttpPaymentProviderAdapter adapter = adapter(url, 1000, 5);

        // 5 failing attempts (2 calls: 3 + 2) open the circuit
        adapter.charge(CHARGE);
        adapter.charge(CHARGE);
        int before = calls.get();
        ProviderOutcome outcome = adapter.charge(CHARGE);

        assertThat(outcome).isEqualTo(new ProviderOutcome.Unavailable("CIRCUIT_OPEN"));
        assertThat(calls.get()).isEqualTo(before);
    }

    @Test
    void refundsUseTheRefundEndpoint() throws Exception {
        String url = start((ex, n) -> {
            if (ex.getRequestURI().getPath().equals("/refunds")) {
                reply(ex, 200, "{\"status\":\"COMPLETED\",\"providerRef\":\"SIM-R\"}");
            } else {
                reply(ex, 404, "{}");
            }
        });

        ProviderOutcome outcome = adapter(url, 1000, 5)
                .refund(new RefundRequest("order-1", "SIM-1", 5000, "MAD", "refund-1"));

        assertThat(outcome).isEqualTo(new ProviderOutcome.Completed("SIM-R"));
    }
}