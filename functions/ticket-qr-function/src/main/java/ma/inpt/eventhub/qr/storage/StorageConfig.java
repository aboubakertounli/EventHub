package ma.inpt.eventhub.qr.storage;

import java.net.URI;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.S3Exception;

@Configuration
public class StorageConfig {

    private static final Logger log = LoggerFactory.getLogger(StorageConfig.class);

    @Bean(destroyMethod = "close")
    S3Client s3Client(StorageProperties props) {
        return S3Client.builder()
                .endpointOverride(URI.create(props.endpoint()))
                .region(Region.of(props.region()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(props.accessKey(), props.secretKey())))
                // MinIO is addressed by path (http://minio:9000/tickets/...), not by virtual host
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .build();
    }

    @Bean
    TicketImageStore ticketImageStore(S3Client s3Client, StorageProperties props) {
        return new S3TicketImageStore(s3Client, props.bucket());
    }

    /**
     * Best effort at startup: object storage may still be booting, in which case uploads are retried by the
     * message listener anyway.
     */
    @Bean
    ApplicationRunner ensureBucket(S3Client s3Client, StorageProperties props) {
        return args -> {
            if (!props.createBucket()) {
                return;
            }
            try {
                s3Client.headBucket(b -> b.bucket(props.bucket()));
            } catch (NoSuchBucketException missing) {
                createBucket(s3Client, props);
            } catch (S3Exception e) {
                if (e.statusCode() == 404) {
                    createBucket(s3Client, props);
                } else {
                    log.warn("Cannot check bucket {}: {}", props.bucket(), e.getMessage());
                }
            } catch (RuntimeException e) {
                log.warn("Object storage not reachable yet ({}); uploads will be retried", e.getMessage());
            }
        };
    }

    private static void createBucket(S3Client s3Client, StorageProperties props) {
        try {
            s3Client.createBucket(b -> b.bucket(props.bucket()));
            log.info("Created bucket {}", props.bucket());
        } catch (RuntimeException e) {
            log.warn("Cannot create bucket {}: {}", props.bucket(), e.getMessage());
        }
    }
}