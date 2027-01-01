package edu.campus.lostfound;

import edu.campus.lostfound.identity.TestBucket;
import java.net.URI;
import java.util.List;
import org.testcontainers.containers.wait.strategy.Wait;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "DEV_PASSWORD=synthetic-test-only")
@ActiveProfiles("local")
class EvidenceAccessTest {
    static final String FILES = "/api/v1/files";
    static final String TOKEN = "X-CSRF-TOKEN";
    static final String BUCKET = "campus-evidence";
    static final String KEY = UUID.randomUUID().toString();
    static final String SECRET = UUID.randomUUID().toString();
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:17-alpine");
    static final GenericContainer<?> STORE = new GenericContainer<>("chrislusf/seaweedfs:4.17")
            .withEnv("AWS_ACCESS_KEY_ID", KEY).withEnv("AWS_SECRET_ACCESS_KEY", SECRET)
            .withCommand("mini", "-dir=/data").withExposedPorts(8333).waitingFor(Wait.forHttp("/healthz"));

    static String endpoint() {
        return "http://" + STORE.getHost() + ":" + STORE.getMappedPort(8333);
    }

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry properties) {
        DB.start();
        if (!STORE.isRunning()) {
            STORE.start();
            try (var client = S3Client.builder().endpointOverride(URI.create(endpoint())).region(Region.US_EAST_1)
                    .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(KEY, SECRET)))
                    .forcePathStyle(true).build()) {
                TestBucket.create(client, BUCKET);
            }
        }
        properties.add("spring.datasource.url", DB::getJdbcUrl);
        properties.add("spring.datasource.username", DB::getUsername);
        properties.add("spring.datasource.password", DB::getPassword);
        properties.add("evidence.endpoint", EvidenceAccessTest::endpoint);
        properties.add("evidence.bucket", () -> BUCKET);
        properties.add("evidence.access-key", () -> KEY);
        properties.add("evidence.secret-key", () -> SECRET);
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    MockMvc mvc;
    MockHttpSession staff;
    MockHttpSession student;
    UUID fileId;
    final UUID location = UUID.randomUUID();
    final UUID claim = UUID.randomUUID();
    final UUID record = UUID.randomUUID();
    static final byte[] PDF = "%PDF-1.7\nSynthetic private content\n%%EOF".getBytes();

    @BeforeEach
    void configure(@Autowired WebApplicationContext web, @Autowired FilterChainProxy security) throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(web).addFilters(security).build();
        staff = login("dev-staff");
        student = login("dev-student");
        fileId = upload(PDF);
        jdbc.update("INSERT INTO evidence_custody(record_id,storage_location_id) VALUES (?,?)", record, location);
        jdbc.update("""
                INSERT INTO ownership_evidence(evidence_id,custody_record_id,file_id,type,submitted_at)
                VALUES (gen_random_uuid(),?,?,'PDF',now())
                """, record, fileId);
        authorize("dev-staff", "R3");
    }

    private UUID upload(byte[] bytes) throws Exception {
        var part = new MockMultipartFile("file", "private.pdf", "application/pdf", bytes);
        var uploaded = mvc.perform(signed(multipart(FILES).file(part).param("purpose", "EVIDENCE"), student))
                .andExpect(status().isCreated()).andReturn().getResponse();
        return UUID.fromString(json.readTree(uploaded.getContentAsByteArray()).get("data").get("fileId").asString());
    }

    private void authorize(String user, String role) {
        jdbc.update("""
                INSERT INTO evidence_scope(account_id,storage_location_id)
                SELECT account_id,? FROM user_account WHERE campus_identity_key=?
                """, location, user);
        jdbc.update("""
                INSERT INTO evidence_grant(account_id,custody_record_id,role_name)
                SELECT account_id,?,? FROM user_account WHERE campus_identity_key=?
                """, record, role, user);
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

    private String path() {
        return FILES + "/" + fileId + "/content";
    }

    @Test
    void previewAndDownloadRequireSeparateAudits() throws Exception {
        for (String disposition : List.of("inline", "attachment")) {
            mvc.perform(get(path()).session(staff).param("disposition", disposition))
                    .andExpect(status().isOk()).andExpect(content().bytes(PDF))
                    .andExpect(content().contentType("application/octet-stream"))
                    .andExpect(header().string("Content-Disposition", disposition))
                    .andExpect(header().string("Cache-Control", "private, no-store"))
                    .andExpect(header().doesNotExist("Location"));
        }
        assertThat(jdbc.queryForList("""
                SELECT detail->>'disposition' FROM audit_log JOIN user_account ON actor_id=account_id
                WHERE campus_identity_key='dev-staff' AND action='EVIDENCE_READ' AND target_type='FILE_OBJECT'
                  AND target_id=? AND occurred_at IS NOT NULL AND result='SUCCESS'
                """, String.class, fileId)).containsExactlyInAnyOrder("inline", "attachment");
    }

    @Test
    void everyRangeIsAuditedAndRechecksTheGrant() throws Exception {
        for (String part : List.of("0-4", "0-4", "-5", (PDF.length - 5) + "-")) {
            boolean first = part.equals("0-4");
            String interval = first ? "0-4" : (PDF.length - 5) + "-" + (PDF.length - 1);
            mvc.perform(get(path()).session(staff).header("Range", "bytes=" + part))
                    .andExpect(status().isPartialContent()).andExpect(content().string(first ? "%PDF-" : "%%EOF"))
                    .andExpect(content().contentType("application/octet-stream"))
                    .andExpect(header().string("Content-Range", "bytes " + interval + "/" + PDF.length))
                    .andExpect(header().string("Content-Disposition", "attachment"))
                    .andExpect(header().string("Accept-Ranges", "bytes"))
                    .andExpect(header().string("Cache-Control", "private, no-store"));
        }
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM audit_log WHERE target_id=? AND action='EVIDENCE_READ'
                  AND detail='{"disposition":"attachment","range":true}'::jsonb
                """, Integer.class, fileId)).isEqualTo(4);
        for (String part : List.of("1000-", "-0", "3-1", "0-1,4-5", "invalid")) {
            mvc.perform(get(path()).session(staff).header("Range", "bytes=" + part))
                    .andExpect(status().is(416)).andExpect(header().string("Content-Range", "bytes */" + PDF.length))
                    .andExpect(content().bytes(new byte[0]));
        }
        jdbc.update("DELETE FROM evidence_grant WHERE custody_record_id=?", record);
        denied(staff);
    }

    private void denied(MockHttpSession session) throws Exception {
        mvc.perform(get(path()).session(session).header("Range", "bytes=0-4"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.data").doesNotExist()).andExpect(header().doesNotExist("Location"))
                .andExpect(header().doesNotExist("Content-Range"));
    }

    @Test
    void restoredObjectMustMatchTheWholeUploadEvenForTheFirstRange() throws Exception {
        var other = PDF.clone();
        other[10] = '!'; // Same length and identical requested prefix, different complete content.
        var otherId = upload(other);
        var key = jdbc.queryForObject("SELECT storage_key FROM file_object WHERE file_id=?", String.class, otherId);
        jdbc.update("UPDATE file_object SET storage_key=? WHERE file_id=?", "evidence/" + UUID.randomUUID(), otherId);
        jdbc.update("UPDATE file_object SET storage_key=? WHERE file_id=?", key, fileId);
        unavailable(get(path()).session(staff).header("Range", "bytes=0-4"), "DEPENDENCY_UNAVAILABLE");
        jdbc.update("UPDATE file_object SET storage_key=? WHERE file_id=?", "evidence/" + UUID.randomUUID(), fileId);
        unavailable(get(path()).session(staff), "DEPENDENCY_UNAVAILABLE");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE target_id=?", Integer.class, fileId))
                .isEqualTo(2);
    }

    private void unavailable(RequestBuilder request, String code) throws Exception {
        var response = mvc.perform(request).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value(code)).andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(header().doesNotExist("Location")).andExpect(header().doesNotExist("Content-Disposition"))
                .andExpect(header().doesNotExist("Content-Range")).andReturn().getResponse();
        assertThat(response.getContentAsString()).doesNotContain("%PDF", "evidence/", "http", fileId.toString());
    }

    private String attachToClaim() {
        jdbc.update("INSERT INTO evidence_claim(claim_id,custody_record_id) VALUES (?,?)", claim, record);
        jdbc.update("UPDATE ownership_evidence SET custody_record_id=NULL,claim_application_id=? WHERE file_id=?",
                claim, fileId);
        return "/api/v1/claims/" + claim + "/evidences";
    }

    @Test
    void claimsAreOffByDefaultIncludingAccessByFileId() throws Exception {
        mvc.perform(get(attachToClaim()).session(staff)).andExpect(status().is(422))
                .andExpect(jsonPath("$.code").value("RULE_DISABLED"));
        denied(staff);
    }

    @Nested
    @TestPropertySource(properties = "features.claims.enabled=true")
    class ClaimsEnabled {
        @Test
        void auditFailureBlocksBothTheManifestAndThePrivateRead() throws Exception {
            String list = attachToClaim();
            jdbc.execute("""
                    ALTER TABLE audit_log ADD CONSTRAINT fail_evidence_audit
                    CHECK (action NOT IN ('EVIDENCE_READ','EVIDENCE_LIST')) NOT VALID
                    """);
            try {
                unavailable(get(list).session(staff), "AUDIT_FAILED");
                unavailable(get(path()).session(staff), "AUDIT_FAILED");
                // A missing object would fail with DEPENDENCY_UNAVAILABLE if the bucket were read first.
                jdbc.update("UPDATE file_object SET storage_key=? WHERE file_id=?", "evidence/" + UUID.randomUUID(), fileId);
                unavailable(get(path()).session(staff).header("Range", "bytes=0-4"), "AUDIT_FAILED");
                denied(student);
            } finally {
                jdbc.execute("ALTER TABLE audit_log DROP CONSTRAINT fail_evidence_audit");
            }
        }

        @Test
        void textEvidenceIsListedWithoutExposingDeletedFiles() throws Exception {
            String list = attachToClaim();
            jdbc.update("UPDATE file_object SET status='DELETED',deleted_at=now() WHERE file_id=?", fileId);
            jdbc.update("""
                    INSERT INTO ownership_evidence(evidence_id,claim_application_id,type,description,submitted_at)
                    VALUES(gen_random_uuid(),?,'TEXT','synthetic description',now())
                    """, claim);
            mvc.perform(get(list).session(staff)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.items.length()").value(1))
                    .andExpect(jsonPath("$.data.items[0].description").value("synthetic description"))
                    .andExpect(jsonPath("$.data.items[0].fileId").doesNotExist());
            jdbc.update("UPDATE evidence_claim SET active=false WHERE claim_id=?", claim);
            mvc.perform(get(list).session(staff)).andExpect(status().isNotFound());
        }

        @Test
        void listReleasesOnlyAuditedMetadataAndDoesNotAuthorizeLaterReads() throws Exception {
            String list = attachToClaim();
            mvc.perform(get(list)).andExpect(status().isUnauthorized());
            mvc.perform(get(list).session(student)).andExpect(status().isForbidden());
            var response = mvc.perform(get(list).session(staff)).andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", "private, no-store"))
                    .andExpect(jsonPath("$.data.claimId").value(claim.toString()))
                    .andExpect(jsonPath("$.data.items[0].fileId").value(fileId.toString()))
                    .andExpect(jsonPath("$.data.items[0].submittedAt").exists())
                    .andExpect(jsonPath("$.data.items[0].type").value("PDF")).andReturn().getResponse();
            var item = json.readTree(response.getContentAsByteArray()).get("data").get("items").get(0);
            assertThat(item.propertyNames()).containsExactlyInAnyOrder(
                    "evidenceId", "fileId", "submittedAt", "type", "description");
            assertThat(jdbc.queryForObject("""
                    SELECT count(*) FROM audit_log JOIN user_account ON actor_id=account_id
                    WHERE action='EVIDENCE_LIST' AND target_type='CLAIM_APPLICATION' AND target_id=?
                      AND campus_identity_key='dev-staff' AND detail='{}'::jsonb
                    """, Integer.class, claim)).isEqualTo(1);
            mvc.perform(get(path()).session(staff)).andExpect(status().isOk()).andExpect(content().bytes(PDF));
            jdbc.update("DELETE FROM evidence_scope WHERE storage_location_id=?", location);
            mvc.perform(get(list).session(staff)).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("OUT_OF_SCOPE")).andExpect(jsonPath("$.data").doesNotExist());
            denied(staff);
        }
    }

    @Test
    void anyMissingPermissionOrInactiveAssociationDeniesTheSameSession() throws Exception {
        denied(new MockHttpSession());
        authorize("dev-student", "R3");
        denied(student); // Even a matching assignment cannot replace the role.
        var admin = login("dev-admin");
        denied(admin);
        authorize("dev-admin", "R4");
        mvc.perform(get(path()).session(admin)).andExpect(status().isOk()).andExpect(content().bytes(PDF));
        jdbc.update("UPDATE evidence_custody SET storage_location_id=? WHERE record_id=?", UUID.randomUUID(), record);
        denied(admin);
        denied(staff);
        jdbc.update("UPDATE evidence_custody SET storage_location_id=?, active=false WHERE record_id=?", location, record);
        denied(staff);
        jdbc.update("UPDATE evidence_custody SET active=true WHERE record_id=?", record);
        jdbc.update("UPDATE file_object SET status='DELETED',deleted_at=now() WHERE file_id=?", fileId);
        denied(staff);
        jdbc.update("UPDATE file_object SET status='ACTIVE',deleted_at=NULL WHERE file_id=?", fileId);
        jdbc.update("DELETE FROM ownership_evidence WHERE file_id=?", fileId);
        denied(staff);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE target_id=?", Integer.class, fileId))
                .isEqualTo(1);
    }

    @Test
    void roleRevocationTakesEffectWithoutANewLogin() throws Exception {
        mvc.perform(get(path()).session(staff)).andExpect(status().isOk());
        var account = jdbc.queryForObject("SELECT account_id FROM user_account WHERE campus_identity_key='dev-staff'",
                UUID.class);
        jdbc.update("DELETE FROM user_account_role WHERE account_id=?", account);
        try {
            denied(staff);
        } finally {
            jdbc.update("INSERT INTO user_account_role(account_id,role_id) SELECT ?,role_id FROM role WHERE name='R3'",
                    account);
        }
    }
}
