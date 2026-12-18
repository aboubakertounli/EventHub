package ma.inpt.eventhub.booking.infrastructure.qr;

import java.io.InputStream;
import java.util.Optional;

import io.minio.GetObjectArgs;
import io.minio.MinioClient;
import io.minio.errors.ErrorResponseException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import ma.inpt.eventhub.booking.application.port.QrStoragePort;
import ma.inpt.eventhub.booking.infrastructure.config.BookingProperties;

/**
 * Fetches QR images rendered by the ticket-qr-function from MinIO. Object key convention:
 * {@code qr/{ticketCode}.png}. Returns empty on a missing object so the API can answer 404.
 */
@Component
public class MinioQrStorage implements QrStoragePort {

    private static final Logger log = LoggerFactory.getLogger(MinioQrStorage.class);

    private final MinioClient client;
    private final String bucket;

    public MinioQrStorage(MinioClient client, BookingProperties properties) {
        this.client = client;
        this.bucket = properties.getMinio().getBucket();
    }

    @Override
    public Optional<byte[]> fetchQr(String ticketCode) {
        String key = "tickets/" + ticketCode + ".png";
        try (InputStream in = client.getObject(
                GetObjectArgs.builder().bucket(bucket).object(key).build())) {
            return Optional.of(in.readAllBytes());
        } catch (ErrorResponseException e) {
            String code = e.errorResponse() == null ? "" : e.errorResponse().code();
            if ("NoSuchKey".equals(code) || "NoSuchBucket".equals(code)) {
                return Optional.empty();
            }
            log.warn("MinIO error fetching QR for {}: {}", ticketCode, code, e);
            return Optional.empty();
        } catch (Exception e) {
            log.warn("Failed to fetch QR for {}", ticketCode, e);
            return Optional.empty();
        }
    }
}
