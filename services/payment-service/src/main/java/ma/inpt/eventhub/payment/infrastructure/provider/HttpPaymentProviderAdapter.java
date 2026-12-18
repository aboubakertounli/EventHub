package ma.inpt.eventhub.payment.infrastructure.provider;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.core.IntervalFunction;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import io.github.resilience4j.retry.RetryRegistry;
import ma.inpt.eventhub.payment.application.port.out.PaymentProviderPort;
import ma.inpt.eventhub.payment.application.port.out.ProviderOutcome;

/**
 * HTTP adapter for {@link PaymentProviderPort} (payment-simulator contract: {@code POST /charges},
 * {@code POST /refunds}).
 *
 * <p>Resilience: per-attempt timeout ({@code PAYMENT_TIMEOUT_MS}, connect + read), retry with exponential backoff
 * limited to 5xx and I/O errors (timeouts, connection failures) and a circuit breaker. The circuit breaker sits
 * <em>inside</em> the retry so each attempt is recorded, and an open circuit short-circuits the remaining attempts.
 */
public class HttpPaymentProviderAdapter implements PaymentProviderPort {

    private static final Logger log = LoggerFactory.getLogger(HttpPaymentProviderAdapter.class);

    public static final String CIRCUIT_BREAKER_NAME = "payment-provider";
    public static final String RETRY_NAME = "payment-provider";

    record ProviderResponse(String status, String providerRef) {}

    private final RestClient client;
    private final CircuitBreaker circuitBreaker;
    private final Retry retry;

    public HttpPaymentProviderAdapter(PaymentProviderProperties props, CircuitBreakerRegistry circuitBreakers,
                                      RetryRegistry retries) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(props.connectTimeoutMs());
        factory.setReadTimeout(props.timeoutMs());
        this.client = RestClient.builder().baseUrl(props.url()).requestFactory(factory).build();

        var cb = props.circuitBreaker();
        this.circuitBreaker = circuitBreakers.circuitBreaker(CIRCUIT_BREAKER_NAME, CircuitBreakerConfig.custom()
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.TIME_BASED)
                .slidingWindowSize(cb.windowSeconds())
                .minimumNumberOfCalls(cb.minimumCalls())
                .failureRateThreshold(cb.failureRateThreshold())
                .waitDurationInOpenState(Duration.ofSeconds(cb.openSeconds()))
                .permittedNumberOfCallsInHalfOpenState(cb.halfOpenCalls())
                .automaticTransitionFromOpenToHalfOpenEnabled(true)
                .recordException(HttpPaymentProviderAdapter::isTransient)
                .build());

        var rt = props.retry();
        this.retry = retries.retry(RETRY_NAME, RetryConfig.custom()
                .maxAttempts(rt.maxAttempts())
                .intervalFunction(IntervalFunction.ofExponentialBackoff(rt.initialBackoffMs(),
                        rt.backoffMultiplier()))
                .retryOnException(HttpPaymentProviderAdapter::isTransient)
                .build());
    }

    @Override
    public ProviderOutcome charge(ChargeRequest request) {
        return execute("charge", () -> post("/charges", new ChargeBody(request.orderId(), request.amountCents(),
                request.currency(), request.idempotencyKey())));
    }

    @Override
    public ProviderOutcome refund(RefundRequest request) {
        return execute("refund", () -> post("/refunds", new RefundBody(request.orderId(),
                request.paymentProviderRef(), request.amountCents(), request.currency(),
                request.idempotencyKey())));
    }

    // ------------------------------------------------------------------ internals

    private record ChargeBody(String orderId, long amountCents, String currency, String idempotencyKey) {}

    private record RefundBody(String orderId, String providerRef, long amountCents, String currency,
                              String idempotencyKey) {}

    private ProviderOutcome execute(String operation, Supplier<ProviderOutcome> call) {
        Supplier<ProviderOutcome> decorated =
                Retry.decorateSupplier(retry, CircuitBreaker.decorateSupplier(circuitBreaker, call));
        try {
            return decorated.get();
        } catch (CallNotPermittedException e) {
            log.warn("Payment provider circuit is open, {} not attempted", operation);
            return new ProviderOutcome.Unavailable("CIRCUIT_OPEN");
        } catch (ProviderClientException e) {
            log.warn("Payment provider rejected {} with HTTP {}", operation, e.status());
            return new ProviderOutcome.Declined("PROVIDER_REJECTED_" + e.status());
        } catch (ProviderServerException e) {
            log.warn("Payment provider {} failed after retries: {}", operation, e.getMessage());
            return new ProviderOutcome.Unavailable("PROVIDER_ERROR");
        } catch (ResourceAccessException e) {
            boolean timeout = hasCause(e, SocketTimeoutException.class) || hasCause(e, HttpTimeoutException.class);
            log.warn("Payment provider {} failed after retries: {}", operation, e.getMessage());
            return new ProviderOutcome.Unavailable(timeout ? "PROVIDER_TIMEOUT" : "PROVIDER_UNREACHABLE");
        }
    }

    private ProviderOutcome post(String path, Object body) {
        return client.post()
                .uri(path)
                .body(body)
                .exchange((req, res) -> {
                    HttpStatusCode status = res.getStatusCode();
                    if (status.is5xxServerError()) {
                        throw new ProviderServerException("HTTP " + status.value());
                    }
                    if (status.is4xxClientError()) {
                        throw new ProviderClientException(status.value());
                    }
                    ProviderResponse response = res.bodyTo(ProviderResponse.class);
                    if (response == null || response.status() == null) {
                        throw new ProviderServerException("empty provider response");
                    }
                    return switch (response.status()) {
                        case "COMPLETED" -> new ProviderOutcome.Completed(response.providerRef());
                        case "DECLINED" -> new ProviderOutcome.Declined("PROVIDER_DECLINED");
                        default -> throw new ProviderServerException("unexpected status " + response.status());
                    };
                });
    }

    /** Transient = worth retrying and worth counting against the circuit breaker. */
    static boolean isTransient(Throwable t) {
        return t instanceof ProviderServerException || t instanceof ResourceAccessException;
    }

    private static boolean hasCause(Throwable t, Class<? extends Throwable> type) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (type.isInstance(c)) {
                return true;
            }
        }
        return false;
    }
}