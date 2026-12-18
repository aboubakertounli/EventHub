package ma.inpt.eventhub.qr.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("minio")
public record StorageProperties(String endpoint, String accessKey, String secretKey, String bucket, String region,
                                boolean createBucket) {

    public StorageProperties {
        if (bucket == null || bucket.isBlank()) {
            bucket = "tickets";
        }
        if (region == null || region.isBlank()) {
            region = "us-east-1";
        }
    }
}