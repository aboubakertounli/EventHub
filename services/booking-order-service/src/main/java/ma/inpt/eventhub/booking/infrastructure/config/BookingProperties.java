package ma.inpt.eventhub.booking.infrastructure.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Booking tunables bound from the {@code booking.*} configuration namespace. */
@ConfigurationProperties(prefix = "booking")
public class BookingProperties {

    private Duration holdTtl = Duration.ofMinutes(10);
    private final Outbox outbox = new Outbox();
    private final Expiry expiry = new Expiry();
    private final Projection projection = new Projection();
    private final Minio minio = new Minio();

    public Duration getHoldTtl() {
        return holdTtl;
    }

    public void setHoldTtl(Duration holdTtl) {
        this.holdTtl = holdTtl;
    }

    public Outbox getOutbox() {
        return outbox;
    }

    public Expiry getExpiry() {
        return expiry;
    }

    public Projection getProjection() {
        return projection;
    }

    public Minio getMinio() {
        return minio;
    }

    public static class Outbox {
        private long relayDelayMs = 1000;

        public long getRelayDelayMs() {
            return relayDelayMs;
        }

        public void setRelayDelayMs(long relayDelayMs) {
            this.relayDelayMs = relayDelayMs;
        }
    }

    public static class Expiry {
        private long pollDelayMs = 5000;

        public long getPollDelayMs() {
            return pollDelayMs;
        }

        public void setPollDelayMs(long pollDelayMs) {
            this.pollDelayMs = pollDelayMs;
        }
    }

    public static class Projection {
        private long pollDelayMs = 2000;

        public long getPollDelayMs() {
            return pollDelayMs;
        }

        public void setPollDelayMs(long pollDelayMs) {
            this.pollDelayMs = pollDelayMs;
        }
    }

    public static class Minio {
        private String endpoint = "http://localhost:9000";
        private String accessKey = "minioadmin";
        private String secretKey = "minioadmin";
        private String bucket = "tickets";

        public String getEndpoint() {
            return endpoint;
        }

        public void setEndpoint(String endpoint) {
            this.endpoint = endpoint;
        }

        public String getAccessKey() {
            return accessKey;
        }

        public void setAccessKey(String accessKey) {
            this.accessKey = accessKey;
        }

        public String getSecretKey() {
            return secretKey;
        }

        public void setSecretKey(String secretKey) {
            this.secretKey = secretKey;
        }

        public String getBucket() {
            return bucket;
        }

        public void setBucket(String bucket) {
            this.bucket = bucket;
        }
    }
}
