package edu.campus.lostfound.identity;

import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.net.URI;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

@Component
class EvidenceStore {
    private final String bucket;
    private final S3Client client;

    EvidenceStore(@Value("${evidence.endpoint}") String endpoint, @Value("${evidence.bucket}") String bucket,
                  @Value("${evidence.access-key}") String key, @Value("${evidence.secret-key}") String secret) {
        this.bucket = bucket;
        // No default credential chain, public bucket, or filesystem fallback.
        client = Stream.of(endpoint, bucket, key, secret).anyMatch(String::isBlank) ? null : S3Client.builder()
                .endpointOverride(URI.create(endpoint)).region(Region.US_EAST_1).forcePathStyle(true)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(key, secret)))
                .overrideConfiguration(c -> c.apiCallTimeout(Duration.ofSeconds(10))).build();
    }

    void put(String key, String mime, byte[] bytes) {
        if (client == null) throw Problem.unavailable();
        try {
            client.putObject(r -> r.bucket(bucket).key(key).contentType(mime), RequestBody.fromBytes(bytes));
        } catch (SdkException ex) {
            throw Problem.unavailable();
        }
    }

    byte[] read(EvidenceAccess.ApprovedFile file) {
        int expectedSize = file.size();
        if (client == null || expectedSize < 1 || expectedSize > 10 * 1024 * 1024) throw Problem.unavailable();
        try (var stream = client.getObject(r -> r.bucket(bucket).key(file.key()))) {
            if (!Long.valueOf(expectedSize).equals(stream.response().contentLength())) {
                stream.abort();
                throw Problem.unavailable();
            }
            byte[] bytes = stream.readNBytes(expectedSize + 1);
            if (bytes.length != expectedSize) throw Problem.unavailable();
            // A matching prefix does not establish that the restored object is the right one.
            var digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            if (!HexFormat.of().formatHex(digest).equals(file.sha256())) throw Problem.unavailable();
            return bytes;
        } catch (IOException | SdkException | NoSuchAlgorithmException ex) {
            throw Problem.unavailable();
        }
    }

    @PreDestroy
    void close() {
        if (client != null) client.close();
    }
}
