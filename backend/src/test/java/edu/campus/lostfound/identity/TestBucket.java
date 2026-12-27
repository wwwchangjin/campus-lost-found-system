package edu.campus.lostfound.identity;

import java.time.Duration;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;

/** Mirror the Compose readiness check: healthz alone does not allocate a writable volume. */
public final class TestBucket {
    private TestBucket() {}

    public static void create(S3Client client, String bucket) {
        client.createBucket(r -> r.bucket(bucket));
        String probe = "evidence/.startup-check";
        client.putObject(r -> r.bucket(bucket).key(probe)
                .overrideConfiguration(c -> c.apiCallTimeout(Duration.ofSeconds(60))), RequestBody.fromString("ready"));
        // The first allocation can precede volume discovery. Check the actual upload prefix
        // with a second write and read-back before handing the bucket to the application.
        client.putObject(r -> r.bucket(bucket).key(probe).contentType("application/pdf")
                .overrideConfiguration(c -> c.apiCallTimeout(Duration.ofSeconds(60))), RequestBody.fromString("verified"));
        var response = client.getObjectAsBytes(r -> r.bucket(bucket).key(probe)
                .overrideConfiguration(c -> c.apiCallTimeout(Duration.ofSeconds(60))));
        if (!"verified".equals(response.asUtf8String())) throw new IllegalStateException("Bucket probe mismatch");
        client.deleteObject(r -> r.bucket(bucket).key(probe));
    }
}
