package edu.campus.lostfound.identity;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import org.testcontainers.containers.wait.strategy.Wait;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "DEV_PASSWORD=synthetic-test-only")
@ActiveProfiles("local")
class EvidenceTest {
    static final String FILES = "/api/v1/files";
    static final String TOKEN = "X-CSRF-TOKEN";
    static final String BUCKET = "campus-evidence";
    static final String KEY = UUID.randomUUID().toString();
    static final String SECRET = UUID.randomUUID().toString();
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:17-alpine");
    static final GenericContainer<?> STORE = new GenericContainer<>("chrislusf/seaweedfs:4.17")
            .withEnv("AWS_ACCESS_KEY_ID", KEY).withEnv("AWS_SECRET_ACCESS_KEY", SECRET)
            .withCommand("mini", "-dir=/data").withExposedPorts(8333)
            .waitingFor(Wait.forHttp("/healthz"));

    static String endpoint() {
        return "http://" + STORE.getHost() + ":" + STORE.getMappedPort(8333);
    }

    static S3Client s3() {
        return S3Client.builder().endpointOverride(URI.create(endpoint())).region(Region.US_EAST_1)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(KEY, SECRET)))
                .forcePathStyle(true).build();
    }

    private void assertStored(UUID id, byte[] expected) {
        var key = jdbc.queryForObject("SELECT storage_key FROM file_object WHERE file_id=?", String.class, id);
        try (var client = s3()) {
            assertThat(client.getObjectAsBytes(r -> r.bucket(BUCKET).key(key)).asByteArray()).isEqualTo(expected);
        }
    }

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry properties) {
        DB.start();
        STORE.start();
        try (var client = s3()) {
            TestBucket.create(client, BUCKET);
        }
        properties.add("spring.datasource.url", DB::getJdbcUrl);
        properties.add("spring.datasource.username", DB::getUsername);
        properties.add("spring.datasource.password", DB::getPassword);
        properties.add("evidence.endpoint", EvidenceTest::endpoint);
        properties.add("evidence.bucket", () -> BUCKET);
        properties.add("evidence.access-key", () -> KEY);
        properties.add("evidence.secret-key", () -> SECRET);
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    MockMvc mvc;
    MockHttpSession student;

    @BeforeEach
    void configure(@Autowired WebApplicationContext web, @Autowired FilterChainProxy security) throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(web).addFilters(security).build();
        student = login("dev-student");
    }

    private MockHttpSession login(String user) throws Exception {
        var session = new MockHttpSession();
        mvc.perform(signed(post("/api/v1/auth/login"), session).contentType("application/json")
                .content("{\"identity\":\"" + user + "\",\"credential\":\"synthetic-test-only\"}"))
                .andExpect(status().isOk());
        return session;
    }

    private <T extends AbstractMockHttpServletRequestBuilder<T>> T signed(T request, MockHttpSession session)
            throws Exception {
        var token = mvc.perform(get("/api/v1/auth/me").session(session)).andReturn().getResponse().getHeader(TOKEN);
        return request.session(session).header(TOKEN, token);
    }

    private MockMultipartFile file(String mime, byte[] bytes) {
        return new MockMultipartFile("file", "do-not-store.pdf", mime, bytes);
    }

    private UUID upload(String mime, byte[] bytes) throws Exception {
        var response = mvc.perform(signed(multipart(FILES).file(file(mime, bytes)).param("purpose", "EVIDENCE"), student))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.code").value("OK"))
                .andExpect(jsonPath("$.data.purpose").value("EVIDENCE"))
                .andExpect(jsonPath("$.data.fileStatus").value("ACTIVE"))
                .andReturn().getResponse();
        var data = json.readTree(response.getContentAsByteArray()).get("data");
        assertThat(data.size()).isEqualTo(3);
        assertThat(response.getHeader("Location")).isNull();
        return UUID.fromString(data.get("fileId").asString());
    }

    static final byte[] PDF = "%PDF-1.7\n1 0 obj\n<< /Type /Catalog >>\nendobj\n%%EOF\n".getBytes();

    @Test
    void uploadIsPrivateAndOwnedByCurrentAccount() throws Exception {
        var id = upload("application/pdf", PDF);
        String key = jdbc.queryForObject("""
                SELECT storage_key FROM file_object JOIN user_account ON owner_id=account_id
                WHERE file_id=? AND campus_identity_key='dev-student' AND purpose='EVIDENCE'
                  AND file_object.status='ACTIVE' AND mime_type='application/pdf' AND size_bytes=?
                """, String.class, id, PDF.length);
        assertThat(jdbc.queryForObject("SELECT sha256_hex FROM file_object WHERE file_id=?", String.class, id))
                .isEqualTo("904636248025ad20fb9c6bd8b700179a2a42edb5df3636e926c7e09055ee3f75");
        assertStored(id, PDF);
        mvc.perform(get(FILES + "/" + id + "/content").param("purpose", "PUBLIC_IMAGE")
                .header("Range", "bytes=0-2")).andExpect(status().isNotFound());
        mvc.perform(get(FILES + "/" + id + "/content").session(student))
                .andExpect(status().isNotFound());
        assertThat(key).doesNotContain("do-not-store");
        var request = HttpRequest.newBuilder(URI.create(endpoint() + "/" + BUCKET + "/" + key)).build();
        try (var client = HttpClient.newHttpClient()) {
            assertThat(client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(403);
        }
    }

    @Test
    void spoofingThePurposeCannotReadOrDeleteAnotherUsersEvidence() throws Exception {
        var id = upload("application/pdf", PDF);
        var stranger = login("dev-admin");
        mvc.perform(get(FILES + "/" + id + "/content").session(stranger).param("purpose", "PUBLIC_IMAGE"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.data").doesNotExist());
        mvc.perform(signed(delete(FILES + "/" + id).param("purpose", "PUBLIC_IMAGE"), stranger))
                .andExpect(status().isNotFound());
        assertStored(id, PDF);
    }

    @Test
    void acceptsImagesAndExactLimitButRejectsSpoofedOversizeOrMultipleParts() throws Exception {
        for (String format : List.of("jpeg", "png")) {
            var image = new java.awt.image.BufferedImage(2, 2, java.awt.image.BufferedImage.TYPE_INT_RGB);
            var out = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(image, format, out);
            upload("image/" + format, out.toByteArray());
        }
        byte[] limit = new byte[10 * 1024 * 1024];
        System.arraycopy(PDF, 0, limit, 0, PDF.length - 6);
        System.arraycopy(PDF, PDF.length - 6, limit, limit.length - 6, 6);
        assertStored(upload("application/pdf", limit), limit);
        var pdf = file("application/pdf", PDF);
        for (var invalid : List.of(file("application/pdf", new byte[0]),
                file("text/plain", PDF), file("image/jpeg", PDF), file("image/png", PDF),
                file("application/pdf", "not pdf".getBytes()), file("application/pdf", new byte[limit.length + 1]))) {
            mvc.perform(signed(multipart(FILES).file(invalid).param("purpose", "EVIDENCE"), student))
                    .andExpect(status().is(422)).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        }
        mvc.perform(signed(multipart(FILES).file(pdf).file(pdf).param("purpose", "EVIDENCE"), student))
                .andExpect(status().is(422));
        mvc.perform(signed(multipart(FILES).file(pdf).param("purpose", "PUBLIC_IMAGE"), student))
                .andExpect(status().is(422));
        mvc.perform(signed(multipart(FILES).file(pdf).param("purpose", "EVIDENCE"), new MockHttpSession()))
                .andExpect(status().isUnauthorized());
        mvc.perform(multipart(FILES).file(pdf).param("purpose", "EVIDENCE").session(student))
                .andExpect(status().isForbidden());
    }

    private UUID account(String identity) {
        return jdbc.queryForObject("SELECT account_id FROM user_account WHERE campus_identity_key=?", UUID.class, identity);
    }

    @Autowired EvidenceFiles files;

    private UUID attach(UUID id, UUID custody) {
        return files.attach(account("dev-student"), id, null, custody, "PHOTO", null);
    }

    @Test
    void onlyOwnerMayWithdrawUnlinkedEvidence() throws Exception {
        var id = upload("application/pdf", PDF);
        var path = FILES + "/" + id;
        mvc.perform(signed(delete(path), login("dev-admin"))).andExpect(status().isNotFound());
        mvc.perform(delete(path).session(student)).andExpect(status().isForbidden());
        mvc.perform(signed(delete(path), student)).andExpect(status().isNoContent()).andExpect(content().string(""));
        mvc.perform(signed(delete(path), student)).andExpect(status().isNotFound());
        mvc.perform(get(path + "/content").session(student)).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("SELECT status='DELETED' AND deleted_at IS NOT NULL FROM file_object WHERE file_id=?",
                Boolean.class, id)).isTrue();
        assertThatThrownBy(() -> attach(id, UUID.randomUUID())).isInstanceOf(Problem.class);
    }

    @Test
    void attachmentChecksOwnershipPurposeTargetAndBothKindsOfReferences() throws Exception {
        var id = upload("application/pdf", PDF);
        var custody = UUID.randomUUID();
        var owner = account("dev-student");
        assertThatThrownBy(() -> files.attach(account("dev-admin"), id, null, custody, "PHOTO", null))
                .isInstanceOf(Problem.class);
        assertThatThrownBy(() -> attach(id, null)).isInstanceOf(Problem.class);
        assertThatThrownBy(() -> files.attach(owner, id, UUID.randomUUID(), custody, "PHOTO", null))
                .isInstanceOf(Problem.class);
        jdbc.update("UPDATE file_object SET purpose='PUBLIC_IMAGE' WHERE file_id=?", id);
        assertThatThrownBy(() -> attach(id, custody)).isInstanceOf(Problem.class);
        jdbc.update("UPDATE file_object SET purpose='EVIDENCE' WHERE file_id=?", id);
        // The old fixture permitted an EVIDENCE file to masquerade as a tip image.
        var post = jdbc.queryForObject("""
                INSERT INTO lost_item_post(publisher_id,category,lost_at,lost_location,description)
                VALUES (?,'其他',now(),'教学楼','盒子') RETURNING post_id
                """, UUID.class, owner);
        var tip = jdbc.queryForObject("""
                INSERT INTO item_tip(lost_item_post_id,submitted_by,seen_at,seen_location,description)
                VALUES (?,?,now(),'教学楼','线索') RETURNING tip_id
                """, UUID.class, post, owner);
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO post_image(file_id,target_type,target_id) VALUES (?, 'ITEM_TIP',?)
                """, id, tip)).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        var evidence = attach(id, custody);
        assertThatThrownBy(() -> attach(id, custody)).isInstanceOf(Problem.class);
        inUse(id);
        assertThat(jdbc.queryForObject("""
                SELECT custody_record_id FROM ownership_evidence JOIN file_object USING(file_id)
                WHERE evidence_id=? AND file_id=? AND claim_application_id IS NULL AND status='ACTIVE'
                """, UUID.class, evidence, id)).isEqualTo(custody);
        assertStored(id, PDF);
        mvc.perform(get(FILES + "/" + id + "/content")).andExpect(status().isNotFound());
    }

    private void inUse(UUID id) throws Exception {
        mvc.perform(signed(delete(FILES + "/" + id), student)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FILE_IN_USE"));
    }

    @Test
    void concurrentAttachAndWithdrawHaveExactlyOneWinner() throws Exception {
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 10; i++) {
                var id = upload("application/pdf", PDF);
                var request = signed(delete(FILES + "/" + id), student);
                var start = new CyclicBarrier(2);
                var owner = account("dev-student");
                var link = pool.submit(() -> {
                    start.await(10, TimeUnit.SECONDS);
                    try {
                        files.attach(owner, id, UUID.randomUUID(), null, "PHOTO", "synthetic");
                        return true;
                    } catch (Problem e) {
                        assertThat(e.status).isEqualTo(404);
                        return false;
                    }
                });
                var withdrawal = pool.submit(() -> {
                    start.await(10, TimeUnit.SECONDS);
                    return mvc.perform(request).andReturn().getResponse().getStatus();
                });
                boolean linked = link.get(20, TimeUnit.SECONDS);
                assertThat(withdrawal.get(20, TimeUnit.SECONDS)).isEqualTo(linked ? 409 : 204);
                assertThat(jdbc.queryForObject("""
                        SELECT status || ':' || count(evidence_id) FROM file_object
                        LEFT JOIN ownership_evidence USING(file_id) WHERE file_id=? GROUP BY status
                        """, String.class, id)).isEqualTo(linked ? "ACTIVE:1" : "DELETED:0");
            }
        }
    }
}
