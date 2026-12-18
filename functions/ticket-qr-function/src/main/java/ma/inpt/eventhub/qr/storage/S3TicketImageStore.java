package ma.inpt.eventhub.qr.storage;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

/** MinIO / S3 implementation (AWS SDK v2). */
public class S3TicketImageStore implements TicketImageStore {

    private final S3Client s3;
    private final String bucket;

    public S3TicketImageStore(S3Client s3, String bucket) {
        this.s3 = s3;
        this.bucket = bucket;
    }

    @Override
    public void put(String objectKey, byte[] png) {
        s3.putObject(PutObjectRequest.builder()
                        .bucket(bucket)
                        .key(objectKey)
                        .contentType("image/png")
                        .build(),
                RequestBody.fromBytes(png));
    }
}