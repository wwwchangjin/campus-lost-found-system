package edu.campus.lostfound.identity;

import edu.campus.lostfound.Application;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.postgresql.PostgreSQLContainer;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PairedRestoreTest {
    private static final String FILES = "/api/v1/files";
    private static final String CSRF = "X-CSRF-TOKEN";
    private static final String DUMP = "/tmp/m2.dump";
    private static final byte[] PDF = "%PDF-1.7\n% synthetic-96-A\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] OTHER = "%PDF-1.7\n% synthetic-96-B\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);

    private record Reference(UUID fileId, UUID evidence, UUID custody, UUID location, String key,
                             String mime, long size, String sha256) {}
    private record Read(UUID id, String disposition) {}
    private record Backup(Reference original, Read priorRead, byte[] dump, byte[] object) {}

    private MockMvc mvc;
    private JdbcTemplate jdbc;

    @Test
    void restoresOriginalReferenceAndEnforcesAccessOnEveryRead() throws Exception {
        Backup backup = backup();
        var target = new Site("restore-96");
        try (target.db; target.store) {
            target.start();
            target.db.copyFileToContainer(Transferable.of(backup.dump), DUMP);
            var restore = target.db.execInContainer("pg_restore", "-U", target.db.getUsername(), "-d",
                    target.db.getDatabaseName(), "--single-transaction", "--exit-on-error", DUMP);
            assertThat(restore.getExitCode()).as(restore.getStderr()).isZero();
            var ref = backup.original;
            try (var s3 = target.client()) {
                assertThat(s3.listObjectsV2(r -> r.bucket(target.bucket)).contents()).isEmpty();
                target.put(s3, ref, backup.object);
                assertThat(target.readObject(s3, ref)).isEqualTo(PDF);
            }
            try (var app = target.application(false)) {
                connect(app);
                assertThat(reference(ref.fileId)).isEqualTo(ref);
                assertThat(jdbc.queryForObject("""
                        SELECT EXISTS (SELECT FROM pg_constraint WHERE contype='f' AND convalidated
                          AND conrelid='ownership_evidence'::regclass AND confrelid='file_object'::regclass)
                        """, Boolean.class)).as("restored evidence-to-file foreign key").isTrue();
                assertThat(reads(ref)).containsExactly(backup.priorRead);
                var staff = login("dev-staff");
                readAndCheckAudit(ref, staff, "inline");
                readAndCheckAudit(ref, staff, "attachment");
                verifyAccess(ref, staff);
                verifyDamagedObjects(target, backup, staff);
                readAndCheckAudit(ref, staff, "inline");
                assertThat(jdbc.update("DELETE FROM evidence_grant WHERE custody_record_id=?", ref.custody)).isOne();
                denied(ref, staff, 404, "NOT_FOUND");
                System.out.printf("Paired restore verified: %d bytes, SHA-256 %s, %d read authorizations%n",
                        ref.size, ref.sha256, reads(ref).size());
            }
        }
    }

    private Backup backup() throws Exception {
        var source = new Site("source-96");
        try (source.db; source.store) {
            source.start();
            Reference ref;
            Read priorRead;
            try (var app = source.application(true)) {
                connect(app);
                ref = submit(app);
                readAndCheckAudit(ref, login("dev-staff"), "inline");
                priorRead = reads(ref).getFirst();
            }
            // No writers remain: both exports belong to the same recovery point.
            var dump = source.db.execInContainer("pg_dump", "-U", source.db.getUsername(), "-d",
                    source.db.getDatabaseName(), "-Fc", "-n", "m1_dev", "-f", DUMP);
            assertThat(dump.getExitCode()).as(dump.getStderr()).isZero();
            try (var s3 = source.client()) {
                return new Backup(ref, priorRead, source.db.copyFileFromContainer(DUMP, InputStream::readAllBytes),
                        source.readObject(s3, ref));
            }
        }
    }

    private Reference submit(ConfigurableApplicationContext app) throws Exception {
        var student = login("dev-student");
        var pdf = new MockMultipartFile("file", "test.pdf", "application/pdf", PDF);
        var response = mvc.perform(multipart(FILES).file(pdf).param("purpose", "EVIDENCE")
                        .session(student).header(CSRF, token(student)))
                .andExpect(status().isCreated()).andReturn().getResponse();
        var data = app.getBean(ObjectMapper.class).readTree(response.getContentAsByteArray()).get("data");
        var id = UUID.fromString(data.get("fileId").asString());
        var owner = jdbc.queryForObject("SELECT account_id FROM user_account WHERE campus_identity_key='dev-student'",
                UUID.class);
        var custody = UUID.randomUUID();
        var location = UUID.randomUUID();
        jdbc.update("INSERT INTO evidence_custody(record_id,storage_location_id) VALUES (?,?)", custody, location);
        var evidence = app.getBean(EvidenceFiles.class).attach(owner, id, null, custody, "PDF", null);
        jdbc.update("""
                INSERT INTO evidence_scope(account_id,storage_location_id)
                SELECT account_id,? FROM user_account WHERE campus_identity_key='dev-staff'
                """, location);
        jdbc.update("""
                INSERT INTO evidence_grant(account_id,custody_record_id,role_name)
                SELECT account_id,?,'R3' FROM user_account WHERE campus_identity_key='dev-staff'
                """, custody);
        var ref = reference(id);
        assertThat(ref.evidence).isEqualTo(evidence);
        return ref;
    }

    private Reference reference(UUID fileId) {
        return jdbc.queryForObject("""
                SELECT file_id, evidence_id, custody_record_id, storage_location_id,
                       storage_key, mime_type, size_bytes, sha256_hex
                FROM file_object JOIN ownership_evidence USING(file_id)
                JOIN evidence_custody ON record_id=custody_record_id
                WHERE file_id=? AND purpose='EVIDENCE' AND status='ACTIVE' AND active
                """, (rs, n) -> new Reference(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class),
                rs.getObject(3, UUID.class), rs.getObject(4, UUID.class), rs.getString(5), rs.getString(6),
                rs.getLong(7), rs.getString(8)), fileId);
    }

    private List<Read> reads(Reference ref) {
        return jdbc.query("""
                SELECT log_id, detail->>'disposition' FROM audit_log JOIN user_account ON actor_id=account_id
                WHERE campus_identity_key='dev-staff' AND action='EVIDENCE_READ' AND target_type='FILE_OBJECT'
                  AND target_id=? AND result='SUCCESS' AND occurred_at IS NOT NULL AND detail->'range'='false'::jsonb
                ORDER BY log_id
                """, (rs, n) -> new Read(rs.getObject(1, UUID.class), rs.getString(2)), ref.fileId);
    }

    private void readAndCheckAudit(Reference ref, MockHttpSession staff, String disposition) throws Exception {
        var before = reads(ref);
        mvc.perform(get(FILES + "/{id}/content", ref.fileId).session(staff).param("disposition", disposition))
                .andExpect(status().isOk()).andExpect(content().bytes(PDF))
                .andExpect(header().string("Content-Disposition", disposition))
                .andExpect(header().string("Cache-Control", "private, no-store"))
                .andExpect(header().doesNotExist("Location"));
        assertAddedRead(ref, before, disposition);
    }

    private void assertAddedRead(Reference ref, List<Read> before, String disposition) {
        assertThat(reads(ref)).containsAll(before).hasSize(before.size() + 1)
                .filteredOn(row -> !before.contains(row)).extracting(Read::disposition).containsExactly(disposition);
    }

    private void verifyAccess(Reference ref, MockHttpSession staff) throws Exception {
        denied(ref, new MockHttpSession(), 404, "NOT_FOUND");
        denied(ref, login("dev-student"), 404, "NOT_FOUND");
        denied(ref, login("dev-admin"), 404, "NOT_FOUND");
        String move = "UPDATE evidence_custody SET storage_location_id=? WHERE record_id=?";
        assertThat(jdbc.update(move, UUID.randomUUID(), ref.custody)).isOne();
        denied(ref, staff, 404, "NOT_FOUND");
        assertThat(jdbc.update(move, ref.location, ref.custody)).isOne();

        String activate = "UPDATE evidence_custody SET active=? WHERE record_id=?";
        assertThat(jdbc.update(activate, false, ref.custody)).isOne();
        denied(ref, staff, 404, "NOT_FOUND");
        assertThat(jdbc.update(activate, true, ref.custody)).isOne();

        // Reject only new read audits, keeping the restored history queryable.
        jdbc.execute("ALTER TABLE audit_log ADD CONSTRAINT stop_read CHECK(action<>'EVIDENCE_READ') NOT VALID");
        denied(ref, staff, 503, "AUDIT_FAILED");
        jdbc.execute("ALTER TABLE audit_log DROP CONSTRAINT stop_read");
    }

    private void verifyDamagedObjects(Site target, Backup backup, MockHttpSession staff) throws Exception {
        var ref = backup.original;
        try (var s3 = target.client()) {
            s3.deleteObject(r -> r.bucket(target.bucket).key(ref.key));
            assertThat(s3.listObjectsV2(r -> r.bucket(target.bucket)).contents()).isEmpty();
            denied(ref, staff, 503, "DEPENDENCY_UNAVAILABLE");
            assertThat(OTHER).hasSameSizeAs(PDF).isNotEqualTo(PDF);
            for (byte[] damaged : List.of(Arrays.copyOf(PDF, PDF.length - 1), OTHER)) {
                target.put(s3, ref, damaged);
                assertThat(s3.getObjectAsBytes(r -> r.bucket(target.bucket).key(ref.key)).asByteArray())
                        .isEqualTo(damaged);
                denied(ref, staff, 503, "DEPENDENCY_UNAVAILABLE");
            }
            target.put(s3, ref, backup.object);
        }
    }

    private void denied(Reference ref, MockHttpSession session, int statusCode, String code) throws Exception {
        var before = reads(ref);
        var response = mvc.perform(get(FILES + "/{id}/content", ref.fileId).session(session))
                .andExpect(status().is(statusCode)).andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.data").doesNotExist()).andExpect(header().doesNotExist("Location"))
                .andExpect(header().doesNotExist("Content-Range"))
                .andExpect(header().doesNotExist("Content-Disposition")).andReturn().getResponse();
        var headers = response.getHeaderNames().stream().map(response::getHeaders).toList();
        assertThat(headers + response.getContentAsString()).doesNotContain(ref.key, "evidence/", "%PDF", "synthetic-96",
                "http://", "https://", "X-Amz-");
        // SUCCESS records authorization before storage I/O, not delivery of the object.
        if (code.equals("DEPENDENCY_UNAVAILABLE")) assertAddedRead(ref, before, "attachment");
        else assertThat(reads(ref)).isEqualTo(before);
    }

    private void connect(ConfigurableApplicationContext app) {
        jdbc = app.getBean(JdbcTemplate.class);
        mvc = MockMvcBuilders.webAppContextSetup((WebApplicationContext) app)
                .addFilters(app.getBean(FilterChainProxy.class)).build();
    }

    private String token(MockHttpSession session) throws Exception {
        return mvc.perform(get("/api/v1/auth/me").session(session)).andReturn().getResponse().getHeader(CSRF);
    }

    private MockHttpSession login(String user) throws Exception {
        var session = new MockHttpSession();
        mvc.perform(post("/api/v1/auth/login").session(session).header(CSRF, token(session))
                        .contentType("application/json")
                        .content("{\"identity\":\"" + user + "\",\"credential\":\"synthetic-test-only\"}"))
                .andExpect(status().isOk());
        return session;
    }

    private static class Site {
        final PostgreSQLContainer db = new PostgreSQLContainer("postgres:17-alpine");
        final String access = UUID.randomUUID().toString();
        final String secret = UUID.randomUUID().toString();
        final String bucket;
        final GenericContainer<?> store;

        Site(String bucket) {
            this.bucket = bucket;
            store = new GenericContainer<>("chrislusf/seaweedfs:4.17")
                    .withEnv("AWS_ACCESS_KEY_ID", access).withEnv("AWS_SECRET_ACCESS_KEY", secret)
                    .withCommand("mini", "-dir=/data").withExposedPorts(8333).waitingFor(Wait.forHttp("/healthz"));
        }

        void start() throws Exception {
            db.start();
            store.start();
            try (var s3 = client()) {
                TestBucket.create(s3, bucket);
            }
            var postgres = db.execInContainer("psql", "-U", db.getUsername(), "-d", db.getDatabaseName(),
                    "-Atc", "SHOW server_version").getStdout().trim();
            var weed = store.execInContainer("weed", "version").getStdout().trim();
            assertThat(postgres).startsWith("17.");
            assertThat(weed).contains("4.17");
            System.out.printf("%s: PostgreSQL %s; %s%n", bucket, postgres, weed);
        }

        String endpoint() {
            return "http://" + store.getHost() + ":" + store.getMappedPort(8333);
        }

        ConfigurableApplicationContext application(boolean initialize) {
            return SpringApplication.run(Application.class, "--spring.profiles.active=local", "--server.port=-1",
                    "--DEV_PASSWORD=synthetic-test-only", "--spring.datasource.url=" + db.getJdbcUrl(),
                    "--spring.datasource.username=" + db.getUsername(), "--spring.datasource.password=" + db.getPassword(),
                    "--spring.sql.init.mode=" + (initialize ? "always" : "never"), "--spring.flyway.enabled=false",
                    "--evidence.endpoint=" + endpoint(), "--evidence.bucket=" + bucket,
                    "--evidence.access-key=" + access, "--evidence.secret-key=" + secret);
        }

        S3Client client() {
            return S3Client.builder().endpointOverride(URI.create(endpoint())).region(Region.US_EAST_1)
                    .forcePathStyle(true).credentialsProvider(StaticCredentialsProvider.create(
                            AwsBasicCredentials.create(access, secret))).build();
        }

        void put(S3Client s3, Reference ref, byte[] bytes) {
            s3.putObject(r -> r.bucket(bucket).key(ref.key).contentType(ref.mime), RequestBody.fromBytes(bytes));
        }

        byte[] readObject(S3Client s3, Reference ref) throws Exception {
            assertThat(s3.listObjectsV2(r -> r.bucket(bucket)).contents()).extracting(o -> o.key())
                    .containsExactly(ref.key);
            var object = s3.getObjectAsBytes(r -> r.bucket(bucket).key(ref.key));
            assertThat(object.response().contentType()).isEqualTo(ref.mime);
            var bytes = object.asByteArray();
            assertThat(bytes.length).isEqualTo(ref.size);
            assertThat(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)))
                    .isEqualTo(ref.sha256);
            try (var http = HttpClient.newHttpClient()) {
                var request = HttpRequest.newBuilder(URI.create(endpoint() + "/" + bucket + "/" + ref.key)).build();
                assertThat(http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(403);
            }
            return bytes;
        }
    }
}
