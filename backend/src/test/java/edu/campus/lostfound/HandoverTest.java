package edu.campus.lostfound;

import java.sql.DriverManager;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"DEV_PASSWORD=synthetic-test-only", "spring.datasource.hikari.maximum-pool-size=14"})
abstract class HandoverApi {
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:17-alpine");
    static final String ROOT = "/api/v1/custody-records/";
    static final String LIST = ROOT + "handover-summaries";
    static final String TOKEN = "X-CSRF-TOKEN";
    static final UUID CUP = UUID.fromString("93000000-0000-4000-8000-000000000001");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        DB.start();
        properties.add("spring.datasource.url", DB::getJdbcUrl);
        properties.add("spring.datasource.username", DB::getUsername);
        properties.add("spring.datasource.password", DB::getPassword);
    }

    @Autowired JdbcTemplate jdbc;
    MockMvc mvc;
    MockHttpSession staff;

    @BeforeEach
    void configure(@Autowired WebApplicationContext web, @Autowired FilterChainProxy security) throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(web).addFilters(security).build();
        staff = login("dev-staff");
    }

    String token(MockHttpSession session) throws Exception {
        return mvc.perform(get("/api/v1/auth/me").session(session)).andReturn().getResponse().getHeader(TOKEN);
    }

    MockHttpSession login(String identity) throws Exception {
        var session = new MockHttpSession();
        mvc.perform(post("/api/v1/auth/login").session(session).header(TOKEN, token(session))
                .contentType("application/json").content("""
                    {"identity":"%s","credential":"synthetic-test-only"}
                    """.formatted(identity))).andExpect(status().isOk());
        return session;
    }

    static final String REQUEST = """
        {"claimId":null,"verificationMethod":"校园卡+特征核对","recipientChecked":true,"secondConfirm":true}
        """;
    @Autowired ObjectMapper json;

    ResultActions confirm(MockHttpSession session, UUID record, UUID key, String body) throws Exception {
        return mvc.perform(post(ROOT + record + "/handover").session(session).header(TOKEN, token(session))
                .header("Idempotency-Key", key).contentType("application/json").content(body));
    }
}

@ActiveProfiles({"local", "production"})
class HandoverDisabledTest extends HandoverApi {
    @Test
    void evenAValidLocalStaffSessionCannotEnableAnUnreviewedProductionFlow() throws Exception {
        mvc.perform(get(LIST).session(staff)).andExpect(status().isForbidden());
        confirm(staff, CUP, UUID.randomUUID(), REQUEST).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
}

@ActiveProfiles({"local", "test"})
@Sql(statements = "TRUNCATE claim_application, claim_dispute, handover_staff_scope, custody_record, custody_event, onsite_verification, handover_record, audit_log, idempotency_key")
@Sql("/local/R__handover.sql")
class HandoverTest extends HandoverApi {
    @Test
    void verificationAloneLeavesStockUntouchedAndSummaryIsScoped() throws Exception {
        mvc.perform(get(LIST)).andExpect(status().isUnauthorized());
        mvc.perform(get(LIST).session(login("dev-student"))).andExpect(status().isForbidden());
        mvc.perform(get(LIST).session(staff)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "private, no-store"))
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[0].custodyRecordId").value(CUP.toString()))
                .andExpect(jsonPath("$.data[0].registrationNo").value("M2-093-001"))
                .andExpect(jsonPath("$.data[0].itemName").value("蓝色水杯"))
                .andExpect(jsonPath("$.data[0].status").value("IN_STORAGE"))
                .andExpect(jsonPath("$.data[0].verificationMethod").value("校园卡+特征核对"))
                .andExpect(jsonPath("$.data[0].canHandover").value(true))
                .andExpect(jsonPath("$.data[1].canHandover").value(false))
                .andExpect(jsonPath("$.data[2].registrationNo").value("M2-093-004"))
                .andExpect(jsonPath("$.data[2].canHandover").value(true))
                .andExpect(jsonPath("$.data[*].recipientId").isEmpty());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM handover_record", Integer.class)).isZero();
    }

    private void facts(int count) {
        for (String table : new String[]{"handover_record", "custody_event", "idempotency_key",
                "audit_log WHERE action='HANDOVER' AND target_type='CUSTODY_RECORD' AND result='SUCCESS'"}) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class)).as(table).isEqualTo(count);
        }
        assertThat(jdbc.queryForObject("SELECT version FROM custody_record WHERE record_id=?", Integer.class, CUP))
                .isEqualTo(count);
        assertThat(jdbc.queryForObject("SELECT status FROM custody_record WHERE record_id=?", String.class, CUP))
                .isEqualTo(count == 1 ? "CLAIMED" : "IN_STORAGE");
    }

    @Test
    void confirmWritesOneBoundHandoverAndNoMorePickupHint() throws Exception {
        var actor = jdbc.queryForObject("SELECT account_id::text FROM user_account WHERE campus_identity_key='dev-staff'", String.class);
        var result = confirm(staff, CUP, UUID.randomUUID(), REQUEST).andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.custodyRecordId").value(CUP.toString()))
                .andExpect(jsonPath("$.data.handedOverBy").value(actor))
                .andExpect(jsonPath("$.data.status").value("CLAIMED"))
                .andExpect(jsonPath("$.data.handedOverAt").isString())
                .andReturn().getResponse();
        var data = json.readTree(result.getContentAsByteArray()).get("data");
        assertThat(jdbc.queryForObject("""
            SELECT h.handover_id::text FROM handover_record h
            JOIN onsite_verification v USING (verification_id, custody_record_id, recipient_id, verification_method)
            JOIN user_account u ON u.account_id=h.recipient_id
            WHERE custody_record_id=? AND campus_identity_key='dev-student' AND second_confirm AND recipient_checked
            """, String.class, CUP)).isEqualTo(data.get("handoverId").asString());
        mvc.perform(get(LIST).session(staff)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].status").value("CLAIMED"))
                .andExpect(jsonPath("$.data[0].canHandover").value(false))
                .andExpect(jsonPath("$.data[0].verificationMethod").doesNotExist())
                .andExpect(jsonPath("$.data[0].handedOverAt").value(data.get("handedOverAt").asString()))
                .andExpect(jsonPath("$.data[0].handedOverBy").value(actor));
        facts(1);
    }

    private static final UUID UMBRELLA = UUID.fromString("93000000-0000-4000-8000-000000000004");
    private static final UUID OTHER_POINT = UUID.fromString("93000000-0000-4000-8000-000000000003");

    private void denied(ResultActions response, int status, String code) throws Exception {
        response.andExpect(status().is(status)).andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.data.handoverId").doesNotExist());
    }

    @Test
    void replayOnlyForSameAuthorizedActorTargetKeyAndCanonicalBody() throws Exception {
        var key = UUID.randomUUID();
        var body = REQUEST.replace("{", "{\"note\":\"synthetic-private\",");
        var original = confirm(staff, CUP, key, body).andExpect(status().isCreated()).andReturn().getResponse();
        var data = json.readTree(original.getContentAsByteArray()).get("data");
        var snapshot = jdbc.queryForObject("SELECT response_body::text FROM idempotency_key WHERE response_status=201", String.class);
        assertThat(json.readTree(snapshot)).isEqualTo(data);
        assertThat(snapshot).doesNotContain("synthetic-private", "verificationMethod", "recipient", "token");
        jdbc.update("UPDATE onsite_verification SET revoked_at=now()");
        jdbc.update("UPDATE handover_record SET handed_over_at=handed_over_at + interval '1 minute'");
        var reordered = REQUEST.replace("}", ",\"note\":\"synthetic-private\"}");
        var replay = confirm(staff, CUP, key, reordered).andExpect(status().isCreated()).andReturn().getResponse();
        assertThat(json.readTree(replay.getContentAsByteArray()).get("data")).isEqualTo(data);
        denied(confirm(staff, UMBRELLA, key, body), 409, "IDEMPOTENCY_CONFLICT");
        denied(confirm(staff, OTHER_POINT, key, body), 403, "OUT_OF_SCOPE");
        denied(confirm(staff, CUP, key, REQUEST), 409, "IDEMPOTENCY_CONFLICT");
        denied(confirm(staff, CUP, key, body.replace("\"claimId\":null,", "")), 409, "IDEMPOTENCY_CONFLICT");
        denied(confirm(staff, CUP, key, body.replace("true", "false")), 409, "IDEMPOTENCY_CONFLICT");
        jdbc.update("""
            INSERT INTO user_account_role(account_id,role_id)
            SELECT account_id,role_id FROM user_account CROSS JOIN role WHERE campus_identity_key='dev-admin' AND name='R3'
            """);
        try {
            jdbc.update("""
                INSERT INTO handover_staff_scope SELECT u.account_id, s.storage_location_id
                FROM user_account u CROSS JOIN handover_staff_scope s WHERE u.campus_identity_key='dev-admin'
                """);
            denied(confirm(login("dev-admin"), CUP, key, body), 409, "IDEMPOTENCY_CONFLICT");
        } finally {
            jdbc.update("""
                DELETE FROM user_account_role WHERE account_id=(SELECT account_id FROM user_account WHERE campus_identity_key='dev-admin')
                  AND role_id=(SELECT role_id FROM role WHERE name='R3')
                """);
        }
        jdbc.update("UPDATE idempotency_key SET created_at=now()-interval '1 day', expires_at=now()-interval '1 second'");
        denied(confirm(staff, CUP, key, body), 409, "IDEMPOTENCY_CONFLICT");
        jdbc.update("DELETE FROM handover_staff_scope");
        denied(confirm(staff, CUP, key, body), 403, "OUT_OF_SCOPE");
        facts(1);
    }

    @Test
    void invalidOrAmbiguousVerificationAndFalseConfirmationNeverDeliver() throws Exception {
        mvc.perform(post(ROOT + CUP + "/handover").session(staff).contentType("application/json").content(REQUEST))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        for (String key : new String[]{"", "not-uuid"}) {
            var post = post(ROOT + CUP + "/handover").session(staff).header(TOKEN, token(staff));
            if (!key.isEmpty()) post.header("Idempotency-Key", key);
            denied(mvc.perform(post.contentType("application/json").content(REQUEST)), 400, "BAD_REQUEST");
        }
        var key = UUID.randomUUID();
        denied(confirm(login("dev-student"), CUP, key, REQUEST), 403, "FORBIDDEN");
        denied(confirm(staff, OTHER_POINT, key, REQUEST), 403, "OUT_OF_SCOPE");
        denied(confirm(staff, CUP, key, REQUEST.replace("校园卡", "口头说明")), 422, "NOT_VERIFIED");
        denied(confirm(staff, CUP, key, REQUEST.replace("null", "\"" + UUID.randomUUID() + "\"")), 422, "NOT_VERIFIED");
        denied(confirm(staff, CUP, key, REQUEST.replace("true,", "false,")), 422, "NOT_VERIFIED");
        denied(confirm(staff, CUP, key, REQUEST.replace("true}", "false}")), 422, "VALIDATION_FAILED");
        denied(confirm(staff, CUP, key, REQUEST.replace("true}", "\"true\"}")), 400, "BAD_REQUEST");
        denied(confirm(staff, CUP, key, REQUEST.replace("{", "{\"recipientId\":\"dev-student\",")), 400, "BAD_REQUEST");
        var missing = UUID.fromString("93000000-0000-4000-8000-000000000002");
        denied(confirm(staff, missing, key, REQUEST), 422, "NOT_VERIFIED");
        jdbc.update("UPDATE custody_record SET onsite_recipient_id=(SELECT account_id FROM user_account WHERE campus_identity_key='dev-admin') WHERE record_id=?", CUP);
        denied(confirm(staff, CUP, key, REQUEST), 422, "NOT_VERIFIED");
        jdbc.update("UPDATE custody_record SET onsite_recipient_id=(SELECT recipient_id FROM onsite_verification WHERE custody_record_id=?) WHERE record_id=?", CUP, CUP);
        jdbc.update("""
            INSERT INTO onsite_verification(custody_record_id, recipient_id, verification_method, expires_at)
            SELECT custody_record_id,recipient_id,'其他核验',expires_at FROM onsite_verification WHERE custody_record_id=?
            """, CUP);
        denied(confirm(staff, CUP, key, REQUEST), 422, "NOT_VERIFIED");
        jdbc.update("UPDATE onsite_verification SET expires_at=now() WHERE custody_record_id=?", CUP);
        denied(confirm(staff, CUP, key, REQUEST), 422, "NOT_VERIFIED");
        jdbc.update("UPDATE onsite_verification SET revoked_at=now() WHERE custody_record_id=?", UMBRELLA);
        denied(confirm(staff, UMBRELLA, key, REQUEST), 422, "NOT_VERIFIED");
        facts(0);
    }

    @Test
    void openDisputeAndAllLiveClaimsBlockBeforeVerificationWithoutSettlingAnyone() throws Exception {
        var key = UUID.randomUUID();
        jdbc.update("INSERT INTO claim_dispute(custody_record_id,status) VALUES (?, 'OPEN')", CUP);
        jdbc.update("INSERT INTO claim_application(custody_record_id,status,applicant_id) SELECT ?, 'PENDING', account_id FROM user_account WHERE campus_identity_key='dev-admin'", CUP);
        denied(confirm(staff, CUP, key, REQUEST), 409, "BLOCKED_BY_DISPUTE");
        jdbc.update("UPDATE claim_dispute SET status='RESOLVED'");
        jdbc.update("UPDATE custody_record SET status='DISPUTED' WHERE record_id=?", CUP);
        denied(confirm(staff, CUP, key, REQUEST), 409, "BLOCKED_BY_DISPUTE");
        jdbc.update("UPDATE custody_record SET status='IN_STORAGE' WHERE record_id=?", CUP);
        for (var state : new String[]{"PENDING", "NEED_MORE", "APPROVED"}) {
            jdbc.update("UPDATE claim_application SET status=?", state);
            mvc.perform(get(LIST).session(staff)).andExpect(jsonPath("$.data[0].canHandover").value(false));
            denied(confirm(staff, CUP, key, REQUEST.replace("校园卡", "无效")), 409, "BLOCKED_BY_APPLICATION");
            assertThat(jdbc.queryForObject("SELECT status FROM claim_application", String.class)).isEqualTo(state);
        }
        facts(0);
        jdbc.update("UPDATE claim_application SET status='REJECTED'");
        jdbc.update("UPDATE custody_record SET status='DISPOSED' WHERE record_id=?", CUP);
        denied(confirm(staff, CUP, key, REQUEST), 409, "ALREADY_DISPOSED");
        jdbc.update("UPDATE custody_record SET status='IN_STORAGE' WHERE record_id=?", CUP);
        confirm(staff, CUP, key, REQUEST.replace("\"recipientChecked\":true,", "")).andExpect(status().isCreated());
        assertThat(jdbc.queryForObject("SELECT recipient_checked FROM handover_record", Boolean.class)).isNull();
        facts(1);
    }

    @ParameterizedTest(name = "{0} simultaneous first submissions")
    @ValueSource(ints = {2,3,4,5,6,7,8,9,10})
    void differentKeysRaceThenAnIndependentAttempt(int clients) throws Exception {
        var responses = race(clients, false);
        var success = responses.stream().filter(r -> r.getStatus() == 201).toList();
        assertThat(success).hasSize(1);
        var data = json.readTree(success.getFirst().getContentAsByteArray()).get("data");
        for (var response : responses) {
            if (response.getStatus() == 201) continue;
            assertThat(response.getStatus()).isEqualTo(409);
            var conflict = json.readTree(response.getContentAsByteArray());
            assertThat(conflict.get("code").asString()).isEqualTo("HANDOVER_CONFLICT");
            assertThat(conflict.at("/data/existingHandoverAt")).isEqualTo(data.get("handedOverAt"));
            assertThat(conflict.at("/data/handedOverBy")).isEqualTo(data.get("handedOverBy"));
        }
        var before = jdbc.queryForMap("SELECT * FROM handover_record");
        confirm(staff, CUP, UUID.randomUUID(), REQUEST).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_CLAIMED"))
                .andExpect(jsonPath("$.data.existingHandoverAt").value(data.get("handedOverAt").asString()));
        assertThat(jdbc.queryForMap("SELECT * FROM handover_record")).isEqualTo(before);
        facts(1);
    }

    @Test
    void simultaneousIdenticalRetriesShareTheWinner() throws Exception {
        var results = race(4, true);
        var first = json.readTree(results.getFirst().getContentAsByteArray()).get("data");
        for (var response : results) {
            assertThat(response.getStatus()).isEqualTo(201);
            assertThat(json.readTree(response.getContentAsByteArray()).get("data")).isEqualTo(first);
        }
        facts(1);
    }

    // Hold stock until every request is in flight in PostgreSQL, not just scheduled in Java.
    private List<MockHttpServletResponse> race(int clients, boolean sameKey) throws Exception {
        token(staff); // Establish the post-login CSRF token before parallel requests.
        var shared = UUID.randomUUID();
        var futures = new ArrayList<Future<MockHttpServletResponse>>();
        try (var pool = Executors.newFixedThreadPool(clients)) {
            try (var gate = DriverManager.getConnection(DB.getJdbcUrl(), DB.getUsername(), DB.getPassword());
                 var lock = gate.prepareStatement("SELECT record_id FROM m1_dev.custody_record WHERE record_id=? FOR UPDATE")) {
                gate.setAutoCommit(false);
                lock.setObject(1, CUP);
                lock.execute();
                for (int i=0; i<clients; i++) {
                    var key = sameKey ? shared : UUID.randomUUID();
                    futures.add(pool.submit(() -> confirm(staff, CUP, key, REQUEST).andReturn().getResponse()));
                }
                await().atMost(Duration.ofSeconds(15)).until(() -> jdbc.queryForObject("""
                    SELECT count(*) FROM pg_stat_activity WHERE datname=current_database() AND wait_event_type='Lock'
                    """, Integer.class) == clients);
                gate.commit();
            }
            var results = new ArrayList<MockHttpServletResponse>();
            for (var future : futures) results.add(future.get(15, TimeUnit.SECONDS));
            return results;
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"custody_record", "handover_record", "custody_event", "audit_log", "idempotency_key"})
    void everyNecessaryWriteRollsBackIncludingVersionAndReservation(String table) throws Exception {
        var key = UUID.randomUUID();
        var original = jdbc.queryForMap("SELECT * FROM custody_record WHERE record_id=?", CUP);
        var allowed = switch (table) {
            case "custody_record" -> "status <> 'CLAIMED'";
            case "audit_log" -> "action <> 'HANDOVER'";
            case "idempotency_key" -> "response_body IS NULL"; // inject only at completion, not reservation
            default -> "false";
        };
        jdbc.execute("ALTER TABLE " + table + " ADD CONSTRAINT inject_failure CHECK (" + allowed + ") NOT VALID");
        try {
            denied(confirm(staff, CUP, key, REQUEST), 503,
                    table.equals("audit_log") ? "AUDIT_FAILED" : "DEPENDENCY_UNAVAILABLE");
            facts(0);
            assertThat(jdbc.queryForMap("SELECT * FROM custody_record WHERE record_id=?", CUP)).isEqualTo(original);
        } finally {
            jdbc.execute("ALTER TABLE " + table + " DROP CONSTRAINT inject_failure");
        }
        confirm(staff, CUP, key, REQUEST).andExpect(status().isCreated());
        facts(1);
    }
}
