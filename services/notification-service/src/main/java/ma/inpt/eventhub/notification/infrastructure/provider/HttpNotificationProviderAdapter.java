package ma.inpt.eventhub.notification.infrastructure.provider;

import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import ma.inpt.eventhub.notification.application.port.out.NotificationProviderPort;

/**
 * HTTP adapter (notification-simulator contract: {@code POST /messages}).
 *
 * <ul>
 *   <li>2xx: sent</li>
 *   <li>5xx (e.g. 503 while the provider is down) and I/O errors / timeouts: retryable</li>
 *   <li>4xx: permanent failure</li>
 * </ul>
 */
public class HttpNotificationProviderAdapter implements NotificationProviderPort {

    private static final Logger log = LoggerFactory.getLogger(HttpNotificationProviderAdapter.class);

    private final RestClient client;

    public HttpNotificationProviderAdapter(NotificationProviderProperties props) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(props.connectTimeoutMs());
        factory.setReadTimeout(props.timeoutMs());
        this.client = RestClient.builder().baseUrl(props.url()).requestFactory(factory).build();
    }

    @Override
    public SendResult send(Message message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("to", message.to());
        body.put("template", message.template());
        body.put("idempotencyKey", message.idempotencyKey());
        body.put("payload", message.payload());
        try {
            return client.post().uri("/messages").body(body).exchange((req, res) -> {
                HttpStatusCode status = res.getStatusCode();
                if (status.is2xxSuccessful()) {
                    return new SendResult.Sent();
                }
                if (status.is4xxClientError()) {
                    return new SendResult.PermanentFailure("HTTP " + status.value());
                }
                return new SendResult.RetryableFailure("HTTP " + status.value());
            });
        } catch (ResourceAccessException e) {
            log.debug("Notification provider unreachable: {}", e.getMessage());
            return new SendResult.RetryableFailure("PROVIDER_UNREACHABLE: " + rootMessage(e));
        } catch (RestClientException e) {
            return new SendResult.RetryableFailure("PROVIDER_ERROR: " + rootMessage(e));
        }
    }

    private static String rootMessage(Throwable t) {
        Throwable root = t;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        return root.getClass().getSimpleName() + (root.getMessage() == null ? "" : " " + root.getMessage());
    }
}