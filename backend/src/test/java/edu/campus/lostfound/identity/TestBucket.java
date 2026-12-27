package edu.campus.lostfound.identity;

import java.time.Duration;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;

/** Mirror the Compose readiness check: healthz alone does not allocate a writable volume. */
public final class TestBucket {
    private TestBucket() {}

    public static void create(S3Client client, String bucket) {
        client.createBucket(r -> r.bucket(bucket));
        String probe = ".startup-check";
        client.putObject(r -> r.bucket(bucket).key(probe)
                .overrideConfiguration(c -> c.apiCallTimeout(Duration.ofSeconds(60))), RequestBody.fromString("ready"));
        client.deleteObject(r -> r.bucket(bucket).key(probe));
    }
}
