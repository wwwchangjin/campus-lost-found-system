package edu.campus.lostfound;

import java.util.*;
import java.util.concurrent.*;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.security.web.FilterChainProxy;
import org.junit.jupiter.api.BeforeEach;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {"DEV_PASSWORD=synthetic-test-only", "posts.found-auto-publish=false"})
@ActiveProfiles("local")
class ApplicationTest {
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        DB.start();
        properties.add("spring.datasource.url", DB::getJdbcUrl);
        properties.add("spring.datasource.username", DB::getUsername);
        properties.add("spring.datasource.password", DB::getPassword);
    }

    @Test
    void connectsToPostgres17(@Autowired JdbcTemplate jdbc) {
        assertThat(jdbc.queryForObject("show server_version", String.class)).startsWith("17.");
    }

    @Autowired JdbcTemplate jdbc;
    MockMvc mvc;

    @BeforeEach
    void configure(@Autowired WebApplicationContext web, @Autowired FilterChainProxy security) {
        mvc = MockMvcBuilders.webAppContextSetup(web).addFilters(security).build();
        jdbc.update("UPDATE login_attempt SET failures=0,locked_until=NULL");
        jdbc.update("DELETE FROM user_account_role");
        jdbc.update("""
            INSERT INTO user_account_role(account_id,role_id)
            SELECT account_id,role_id FROM user_account CROSS JOIN role
            WHERE (campus_identity_key='dev-admin' AND name='R4')
               OR (campus_identity_key='dev-student' AND name='R2')
            """);
        jdbc.update("DELETE FROM audit_log");
        jdbc.execute("TRUNCATE lost_post_history, ownership_evidence, post_image, file_object, item_tip, lost_item_post, found_item_post");
    }

    static final String ROOT = "/api/v1";
    static final String ME = ROOT + "/auth/me";
    static final String USERS = ROOT + "/admin/users";
    static final String LOGS = ROOT + "/admin/audit-logs";
    static final String TOKEN = "X-CSRF-TOKEN";

    private String id(String name) {
        return jdbc.queryForObject("SELECT account_id::text FROM user_account WHERE campus_identity_key=?",
                String.class, name);
    }

    private MockHttpServletRequestBuilder withToken(MockHttpServletRequestBuilder builder, MockHttpSession session)
            throws Exception {
        String token = mvc.perform(get(ME).session(session)).andReturn().getResponse().getHeader(TOKEN);
        return builder.session(session).header(TOKEN, token).contentType("application/json");
    }

    private MockHttpServletRequestBuilder login(MockHttpSession session, String user, String password) throws Exception {
        return withToken(post(ROOT + "/auth/login"),session)
                .content("{\"identity\":\"" + user + "\",\"credential\":\"" + password + "\"}");
    }

    private MockHttpSession signedIn(String user) throws Exception {
        var session = new MockHttpSession();
        String previous = session.getId();
        mvc.perform(login(session,user,"synthetic-test-only")).andExpect(status().isOk());
        assertThat(session.getId()).isNotEqualTo(previous);
        return session;
    }

    private MockHttpServletRequestBuilder grant(MockHttpSession session, String target, String role) throws Exception {
        return withToken(put(USERS + "/" + target + "/roles"), session)
                .content("{\"roles\":[\"" + role + "\"],\"reason\":\"integration test\"}");
    }

    @Test
    void requiresAuthenticationAndCsrf() throws Exception {
        mvc.perform(get(ME)).andExpect(status().isUnauthorized()).andExpect(header().exists(TOKEN));
        mvc.perform(get(USERS)).andExpect(status().isUnauthorized());
        mvc.perform(post(ROOT + "/auth/login")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        var student = signedIn("dev-student");
        mvc.perform(get(USERS).session(student)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.data").doesNotExist());
        mvc.perform(grant(student,id("dev-student"),"R4")).andExpect(status().isForbidden());
        mvc.perform(post(ROOT + "/auth/logout").session(student)).andExpect(status().isForbidden());
        mvc.perform(withToken(post(ROOT + "/auth/logout"),student)).andExpect(status().isNoContent());
        assertThat(student.isInvalid()).isTrue();
    }

    @Test
    void fifthFailureLocksAndExpiryAllowsLogin() throws Exception {
        var session = new MockHttpSession();
        for (int i = 1; i <= 5; i++) {
            mvc.perform(login(session,"dev-student","incorrect")).andExpect(status().is(i == 5 ? 429 : 401));
        }
        mvc.perform(login(session,"dev-student","synthetic-test-only")).andExpect(status().isTooManyRequests());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE action='SYSTEM_LOGIN_LOCKED'",
                Integer.class)).isOne();
        jdbc.update("UPDATE login_attempt SET locked_until=now()-interval '1 minute' WHERE failures=5");
        mvc.perform(login(session,"dev-student","synthetic-test-only")).andExpect(status().isOk());
    }

    @Test
    void adminChangesAreAuditedAndAffectExistingSessions() throws Exception {
        var admin = signedIn("dev-admin");
        var student = signedIn("dev-student");
        String target = id("dev-student");
        mvc.perform(get(USERS).session(admin).param("keyword","同学")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].maskedIdentity").value("***ent"));
        mvc.perform(get(USERS).session(admin).param("pageSize","101")).andExpect(status().is(422));
        mvc.perform(grant(admin,target,"R1")).andExpect(status().is(422));
        mvc.perform(grant(admin,target,"R3")).andExpect(status().isOk());
        mvc.perform(get(ME).session(student)).andExpect(jsonPath("$.data.roles[0]").value("R3"));
        mvc.perform(grant(admin,target,"R4")).andExpect(status().isOk());
        mvc.perform(get(LOGS).session(student).param("actor",id("dev-admin")).param("action","ROLE_CHANGED"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(2))
            .andExpect(jsonPath("$.data.items[0].detail.before[0]").value("R3"))
            .andExpect(jsonPath("$.data.items[0].detail.after[0]").value("R4"))
            .andExpect(jsonPath("$.data.items[0].detail.reason").value("integration test"));
        mvc.perform(grant(admin,target,"R2")).andExpect(status().isOk());
        mvc.perform(get(LOGS).session(student)).andExpect(status().isForbidden());
        mvc.perform(grant(admin,id("dev-admin"),"R2")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LAST_ADMIN"));
    }

    @Test
    void revokedAdminCannotWriteWithTheSameSessionAndValidCsrf() throws Exception {
        var admin = signedIn("dev-admin");
        var student = signedIn("dev-student");
        String target = id("dev-student");
        mvc.perform(grant(admin, target, "R4")).andExpect(status().isOk());
        var queued = grant(student, target, "R4");
        mvc.perform(grant(admin, target, "R2")).andExpect(status().isOk());
        mvc.perform(queued).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.data").doesNotExist());
        mvc.perform(get(ME).session(student)).andExpect(jsonPath("$.data.roles[0]").value("R2"));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE action='ROLE_CHANGED'",
                Integer.class)).isEqualTo(2);
    }

    @Test
    void auditFailureRollsBackGrants() throws Exception {
        var admin = signedIn("dev-admin");
        jdbc.execute("ALTER TABLE audit_log ADD CONSTRAINT inject_failure CHECK (false)");
        try {
            mvc.perform(grant(admin,id("dev-student"),"R4")).andExpect(status().is(503))
                    .andExpect(jsonPath("$.code").value("AUDIT_FAILED"));
            mvc.perform(get(USERS).session(admin).param("keyword","同学"))
                    .andExpect(jsonPath("$.data.items[0].roles[0]").value("R2"));
        } finally {
            jdbc.execute("ALTER TABLE audit_log DROP CONSTRAINT inject_failure");
        }
    }

    @Test
    void concurrentSelfDemotionsLeaveExactlyOneAdministrator() throws Exception {
        var admin = signedIn("dev-admin");
        String target = id("dev-student");
        mvc.perform(grant(admin,target,"R4")).andExpect(status().isOk());
        var student = signedIn("dev-student");
        var requests = List.of(grant(admin,id("dev-admin"),"R2"), grant(student,target,"R2"));
        var start = new CyclicBarrier(2);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var results = requests.stream().map(request -> executor.submit(() -> {
                start.await(10,TimeUnit.SECONDS);
                return mvc.perform(request).andReturn().getResponse().getStatus();
            })).toList();
            assertThat(List.of(results.getFirst().get(),results.getLast().get())).containsExactlyInAnyOrder(200,409);
        }
        assertThat(jdbc.queryForObject("""
            SELECT count(*) FROM user_account_role JOIN role USING(role_id) WHERE name='R4'
            """,Integer.class)).isOne();
    }

    private static final String LOST = ROOT + "/lost-posts";
    private static final String SAMPLE = """
            {"category":"生活用品","lostAt":"2025-01-01T00:00:00Z","lostLocation":"图书馆","description":"蓝色折伞"}
            """.strip();

    private UUID createdId(org.springframework.test.web.servlet.ResultActions result) throws Exception {
        String text = result.andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        return UUID.fromString(new tools.jackson.databind.ObjectMapper().readTree(text).path("data").path("id").asString());
    }

    @Test
    void publishRequiresR2AndFiltersBeforeCommit() throws Exception {
        var student = signedIn("dev-student");
        mvc.perform(post(LOST).session(student).content(SAMPLE)).andExpect(status().isForbidden());
        mvc.perform(withToken(post(LOST), new MockHttpSession()).content(SAMPLE)).andExpect(status().isUnauthorized());
        mvc.perform(withToken(post(LOST), signedIn("dev-admin")).content(SAMPLE)).andExpect(status().isForbidden());
        mvc.perform(withToken(post(LOST), student).content(SAMPLE.replace("图书馆", " ")))
                .andExpect(status().is(422)).andExpect(jsonPath("$.errors[0].field").value("lostLocation"));
        mvc.perform(withToken(post(LOST), student).content(SAMPLE.replace("蓝色折伞", "000000000000000000")))
                .andExpect(status().is(422)).andExpect(jsonPath("$.code").value("SENSITIVE_CONTENT"));
        mvc.perform(withToken(post(LOST), student).content(SAMPLE.replace("2025-", "2099-"))).andExpect(status().is(422));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM lost_item_post", Integer.class)).isZero();
        var postId = createdId(mvc.perform(withToken(post(LOST), student).content(SAMPLE))
                .andExpect(jsonPath("$.data.status").value("SEARCHING"))
                .andExpect(jsonPath("$.data.publicPreview.version").doesNotHaveJsonPath()));
        mvc.perform(get(ROOT + "/public/items").param("keyword","蓝色折伞"))
                .andExpect(jsonPath("$.data.items[0].id").value(postId.toString()));
    }

    @Test
    void imageIsPrivateUntilAttachedAndSecondAttachmentRollsBack() throws Exception {
        var user = signedIn("dev-student");
        var buffer = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(2, 2, 1), "png", buffer);
        String token = mvc.perform(get(ME).session(user)).andReturn().getResponse().getHeader(TOKEN);
        var file = new org.springframework.mock.web.MockMultipartFile("file", "sample.png", "image/png", buffer.toByteArray());
        mvc.perform(multipart(ROOT + "/files").file(file).param("purpose","PUBLIC_IMAGE").session(user).header(TOKEN,token))
                .andExpect(status().isCreated());
        var image = jdbc.queryForObject("SELECT file_id FROM file_object", UUID.class);
        var path = ROOT + "/files/" + image;
        mvc.perform(get(path + "/content")).andExpect(status().isNotFound());
        mvc.perform(get(path + "/content").session(user)).andExpect(status().isOk());
        mvc.perform(withToken(delete(path), signedIn("dev-admin"))).andExpect(status().isNotFound());
        mvc.perform(multipart(ROOT + "/files").file(file).param("purpose", "PUBLIC_IMAGE", "EVIDENCE")
                .session(user).header(TOKEN, token)).andExpect(status().is(422));
        String payload = SAMPLE.replace("}", ",\"images\":[\"" + image + "\"]}");
        var id = createdId(mvc.perform(withToken(post(LOST), user).content(payload)));
        mvc.perform(get(ROOT + "/public/items/" + id)).andExpect(jsonPath("$.data.images[0]").value(image.toString()));
        mvc.perform(get(path + "/content")).andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        mvc.perform(withToken(delete(path), user).param("purpose", "EVIDENCE")).andExpect(status().isConflict());
        jdbc.update("UPDATE lost_item_post SET search_status='TAKEN_DOWN' WHERE post_id=?", id);
        mvc.perform(get(path + "/content").header("Range", "bytes=0-1")).andExpect(status().isNotFound());
        mvc.perform(withToken(post(LOST), user).content(payload)).andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM lost_item_post", Integer.class)).isOne();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM post_image", Integer.class)).isOne();
    }

    @Test
    void aPublicPostDoesNotMakeItsTipImagePublic() throws Exception {
        var user = signedIn("dev-student");
        var postId = createdId(mvc.perform(withToken(post(LOST), user).content(SAMPLE)));
        var buffer = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(2, 2, 1), "png", buffer);
        var file = new org.springframework.mock.web.MockMultipartFile("file", "tip.png", "image/png", buffer.toByteArray());
        var token = mvc.perform(get(ME).session(user)).andReturn().getResponse().getHeader(TOKEN);
        mvc.perform(multipart(ROOT + "/files").file(file).param("purpose","PUBLIC_IMAGE").session(user).header(TOKEN,token))
                .andExpect(status().isCreated());
        var image = jdbc.queryForObject("SELECT file_id FROM file_object", UUID.class);
        var tip = jdbc.queryForObject("""
                INSERT INTO item_tip(lost_item_post_id,submitted_by,seen_at,seen_location,description)
                VALUES (?,?,now(),'教室','线索') RETURNING tip_id
                """, UUID.class, postId, UUID.fromString(id("dev-student")));
        jdbc.update("INSERT INTO post_image(file_id,target_type,target_id) VALUES (?,'ITEM_TIP',?)", image, tip);
        String url = ROOT + "/files/" + image + "/content";
        mvc.perform(get(url).session(user)).andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        mvc.perform(get(ROOT + "/public/items/" + postId)).andExpect(jsonPath("$.data.images").isEmpty());
        for (var request : List.of(get(url), get(url).header("Range", "bytes=0-1"))) {
            mvc.perform(request).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"))
                    .andExpect(header().doesNotExist("Content-Range")).andExpect(jsonPath("$.data").doesNotExist());
        }
    }

    @Test
    void foundRegistrationDoesNotAutoPublishOrExposePrivateFields() throws Exception {
        var student = signedIn("dev-student");
        String endpoint = ROOT + "/found-posts";
        String input = """
                {"category":"电子产品","foundAt":"2025-01-02T00:00:00Z","foundLocation":"操场",
                 "publicDescription":"白色耳机","privateFeatures":"内侧刻字ABC"}
                """;
        mvc.perform(withToken(post(endpoint), new MockHttpSession()).content(input)).andExpect(status().isUnauthorized());
        mvc.perform(withToken(post(endpoint), signedIn("dev-admin")).content(input)).andExpect(status().isForbidden());
        mvc.perform(withToken(post(endpoint), student).content(input.replace("操场", " ")))
                .andExpect(status().is(422)).andExpect(jsonPath("$.errors[0].field").value("foundLocation"));
        for (String text : List.of("内侧刻字ABC", "编号１２３４５６", "设备口令：open", "123-456-789")) {
            mvc.perform(withToken(post(endpoint), student).content(input.replace("白色耳机", text)))
                    .andExpect(status().is(422)).andExpect(jsonPath("$.code").value("SENSITIVE_CONTENT"));
        }
        var id = createdId(mvc.perform(withToken(post(endpoint), student).content(input))
                .andExpect(jsonPath("$.data.status").value("PENDING_VERIFY"))
                .andExpect(jsonPath("$.data.publicPreview").doesNotExist())
                .andExpect(jsonPath("$.data.privateFeatures").doesNotExist()));
        assertThat(jdbc.queryForObject("SELECT private_features FROM found_item_post", String.class)).isEqualTo("内侧刻字ABC");
        mvc.perform(get(ROOT + "/public/items/" + id)).andExpect(status().isNotFound());
        mvc.perform(get(ROOT + "/public/items")).andExpect(jsonPath("$.data.total").value(0));
        // Simulate a reviewed record, without introducing an approval endpoint.
        jdbc.update("UPDATE found_item_post SET publication_status='PUBLISHED' WHERE post_id=?", id);
        mvc.perform(get(ROOT + "/public/items/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.custody.state").value("NOT_RECEIVED"))
                .andExpect(jsonPath("$.data.privateFeatures").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.data.summary").value("白色耳机"));
        mvc.perform(get(ROOT + "/public/items").param("keyword","刻字ABC")).andExpect(jsonPath("$.data.total").value(0));
        for (int n = 0; n < 9; n++) {
            mvc.perform(withToken(post(LOST), student).content(SAMPLE)).andExpect(status().isCreated());
        }
        mvc.perform(withToken(post(endpoint), student).content(input)).andExpect(status().isTooManyRequests());
    }

    @Test
    void maintenanceChecksOwnershipAndKeepsOnlyFivePreviousVersions() throws Exception {
        var owner = signedIn("dev-student");
        var postId = createdId(mvc.perform(withToken(post(LOST), owner).content(SAMPLE)));
        String endpoint = LOST + "/" + postId;
        jdbc.update("""
                INSERT INTO user_account_role(account_id,role_id)
                SELECT account_id,role_id FROM user_account CROSS JOIN role
                WHERE campus_identity_key='dev-staff' AND name='R2'
                """);
        var other = signedIn("dev-staff");
        mvc.perform(get(LOST).session(other)).andExpect(jsonPath("$.data.items").isEmpty());
        mvc.perform(get(LOST).session(owner)).andExpect(jsonPath("$.data.items[0].id").value(postId.toString()));
        var original = jdbc.queryForMap("SELECT * FROM lost_item_post WHERE post_id=?", postId);
        String found = "{\"status\":\"FOUND\",\"version\":0}";
        mvc.perform(withToken(patch(endpoint), other).content(found))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("NOT_OWNER"));
        mvc.perform(withToken(patch(endpoint), owner).content("{\"status\":\"FOUND\"}"))
                .andExpect(status().is(422)).andExpect(jsonPath("$.errors[0].field").value("version"));
        mvc.perform(withToken(patch(endpoint), owner).content("{\"version\":0,\"description\":\"证件000000000000000000\"}"))
                .andExpect(status().is(422)).andExpect(jsonPath("$.code").value("SENSITIVE_CONTENT"));
        assertThat(jdbc.queryForMap("SELECT * FROM lost_item_post WHERE post_id=?", postId)).isEqualTo(original);

        for (int v = 0; v < 6; v++) {
            String input = "{\"description\":\"折伞" + v + "\",\"version\":" + v + "}";
            mvc.perform(withToken(patch(endpoint), owner).content(input))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(v + 1));
        }
        mvc.perform(withToken(patch(endpoint), owner).content(found))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
        mvc.perform(withToken(patch(endpoint), owner).content("{\"status\":\"FOUND\",\"version\":6}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(7));
        mvc.perform(get(ROOT + "/public/items")).andExpect(jsonPath("$.data.total").value(0));
        mvc.perform(get(ROOT + "/public/items/" + postId)).andExpect(jsonPath("$.data.status").value("FOUND"))
                .andExpect(jsonPath("$.data.summary").value("折伞5"));
        mvc.perform(withToken(patch(endpoint), owner).content("{\"status\":\"SEARCHING\",\"version\":7,\"confirm\":true}"))
                .andExpect(status().is(422)).andExpect(jsonPath("$.code").value("INVALID_TRANSITION"));
        assertThat(jdbc.queryForList("SELECT version FROM lost_post_history ORDER BY version", Integer.class))
                .containsExactly(2, 3, 4, 5, 6);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM audit_log WHERE actor_id=? AND target_id=? AND action='LOST_POST_UPDATED'
                """, Integer.class, UUID.fromString(id("dev-student")), postId)).isEqualTo(7);
        jdbc.update("UPDATE lost_item_post SET search_status='TAKEN_DOWN' WHERE post_id=?", postId);
        mvc.perform(withToken(patch(endpoint), owner).content(found))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_TAKEN_DOWN"));
    }

    @Test
    void publisherLosingR2CannotPatchWithTheSameSessionAndToken() throws Exception {
        var owner = signedIn("dev-student");
        var admin = signedIn("dev-admin");
        var postId = createdId(mvc.perform(withToken(post(LOST), owner).content(SAMPLE)));
        String path = LOST + "/" + postId;
        mvc.perform(withToken(patch(path), owner).content("{\"version\":0,\"description\":\"蓝色雨伞\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.version").value(1));
        var queued = withToken(patch(path), owner).content("{\"version\":1,\"status\":\"FOUND\"}");
        String current = "SELECT * FROM lost_item_post WHERE post_id=?";
        String snapshots = "SELECT * FROM lost_post_history WHERE post_id=? ORDER BY version";
        var before = jdbc.queryForMap(current, postId);
        var history = jdbc.queryForList(snapshots, postId);
        assertThat(history).hasSize(1);

        mvc.perform(grant(admin, id("dev-student"), "R3")).andExpect(status().isOk());
        mvc.perform(queued).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.data").doesNotExist());
        assertThat(jdbc.queryForMap(current, postId)).isEqualTo(before);
        assertThat(jdbc.queryForList(snapshots, postId)).isEqualTo(history);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE target_id=? AND action='LOST_POST_UPDATED'",
                Integer.class, postId)).isOne();
    }

    @Test
    void auditFailureRollsBackPostAndExistingHistory() throws Exception {
        var owner = signedIn("dev-student");
        var postId = createdId(mvc.perform(withToken(post(LOST), owner).content(SAMPLE)));
        String path = LOST + "/" + postId;
        // Fill the history first: the failed sixth edit must undo both INSERT and pruning.
        for (int v = 0; v < 5; v++) {
            mvc.perform(withToken(patch(path), owner).content(
                    "{\"description\":\"雨伞" + v + "\",\"version\":" + v + "}")).andExpect(status().isOk());
        }
        String current = "SELECT * FROM lost_item_post WHERE post_id=?";
        String snapshots = "SELECT * FROM lost_post_history WHERE post_id=? ORDER BY version";
        String audit = "SELECT * FROM audit_log WHERE target_type='LOST_POST' AND target_id=? ORDER BY occurred_at";
        var before = jdbc.queryForMap(current, postId);
        var history = jdbc.queryForList(snapshots, postId);
        var records = jdbc.queryForList(audit, postId);
        assertThat(history).hasSize(5);
        assertThat(records).hasSize(5);
        jdbc.execute("ALTER TABLE audit_log ADD CONSTRAINT fail_lost_audit CHECK (action <> 'LOST_POST_UPDATED') NOT VALID");
        try {
            mvc.perform(withToken(patch(path), owner)
                    .content("{\"description\":\"不应保存\",\"status\":\"FOUND\",\"version\":5}"))
                    .andExpect(status().is(503)).andExpect(jsonPath("$.code").value("AUDIT_FAILED"))
                    .andExpect(jsonPath("$.data").doesNotExist());
            assertThat(jdbc.queryForMap(current, postId)).isEqualTo(before);
            assertThat(jdbc.queryForList(snapshots, postId)).isEqualTo(history);
            assertThat(jdbc.queryForList(audit, postId)).isEqualTo(records);
        } finally {
            jdbc.execute("ALTER TABLE audit_log DROP CONSTRAINT fail_lost_audit");
        }
    }

    @Test
    void mineFiltersBeforePaginationAndUsesStableOrdering() throws Exception {
        var owner = signedIn("dev-student");
        jdbc.update("""
                INSERT INTO user_account_role(account_id,role_id)
                SELECT account_id,role_id FROM user_account CROSS JOIN role
                WHERE campus_identity_key='dev-staff' AND name='R2'
                """);
        var other = signedIn("dev-staff");
        var otherPost = createdId(mvc.perform(withToken(post(LOST), other).content(SAMPLE)));
        jdbc.update("""
                INSERT INTO lost_item_post(post_id,publisher_id,category,lost_at,lost_location,description,
                                           search_status,updated_at)
                SELECT ('00000000-0000-0000-0000-' || lpad(n::text,12,'0'))::uuid, ?, '学习', now(), '教室',
                       '笔记本' || n, CASE n WHEN 12 THEN 'TAKEN_DOWN' WHEN 11 THEN 'FOUND'
                       WHEN 10 THEN 'CLOSED' ELSE 'SEARCHING' END,
                       CASE WHEN n>=11 THEN '2025-02-01'::timestamptz ELSE '2025-01-01'::timestamptz END
                  FROM generate_series(1,12) n ORDER BY n DESC
                """, UUID.fromString(id("dev-student")));
        mvc.perform(get(LOST).session(owner)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control","no-store"))
                .andExpect(jsonPath("$.data.items.length()").value(10))
                .andExpect(jsonPath("$.data.items[0].summary").value("笔记本11"))
                .andExpect(jsonPath("$.data.items[1].summary").value("笔记本1"))
                .andExpect(jsonPath("$.data.items[9].summary").value("笔记本9"))
                .andExpect(jsonPath("$.data.hasNext").value(true));
        mvc.perform(get(LOST).session(owner).param("page","2"))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].summary").value("笔记本10"))
                .andExpect(jsonPath("$.data.hasNext").value(false));
        mvc.perform(get(LOST).session(owner).param("page","3"))
                .andExpect(jsonPath("$.data.items").isEmpty()).andExpect(jsonPath("$.data.hasNext").value(false));
        mvc.perform(get(LOST).session(other).param("publisherId", id("dev-student")))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(otherPost.toString()))
                .andExpect(jsonPath("$.data.hasNext").value(false));
        mvc.perform(get(LOST).session(owner).param("page","0")).andExpect(status().is(422));
        mvc.perform(get(LOST).session(owner).param("page","abc")).andExpect(status().isBadRequest());
        mvc.perform(get(LOST)).andExpect(status().isUnauthorized());
        mvc.perform(get(LOST).session(signedIn("dev-admin"))).andExpect(status().isForbidden());
    }

    @Test
    void competingEditsOnlyCommitOnce() throws Exception {
        var owner = signedIn("dev-student");
        var id = createdId(mvc.perform(withToken(post(LOST), owner).content(SAMPLE)));
        var requests = List.of(
            withToken(patch(LOST + "/" + id), owner).content("{\"status\":\"FOUND\",\"version\":0}"),
            withToken(patch(LOST + "/" + id), owner).content("{\"status\":\"CLOSED\",\"version\":0}"));
        var start = new CyclicBarrier(2);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var results = requests.stream().map(request -> pool.submit(() -> {
                start.await(10,TimeUnit.SECONDS);
                return mvc.perform(request).andReturn().getResponse().getStatus();
            })).toList();
            assertThat(List.of(results.getFirst().get(), results.getLast().get())).containsExactlyInAnyOrder(200,409);
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM lost_post_history", Integer.class)).isOne();
    }

    @Test
    void publicItemsFilterBeforeCountingAndRestrictVersionToOwner() throws Exception {
        String path = ROOT + "/public/items";
        var owner = UUID.fromString(id("dev-student"));
        var lost = UUID.randomUUID();
        var hidden = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO lost_item_post(post_id,publisher_id,category,lost_at,lost_location,description,version)
                VALUES (?,?,'生活用品','2026-01-03T00:00Z','图书馆','蓝伞100%',5)
                """, lost, owner);
        String insertFound = """
                INSERT INTO found_item_post(post_id,publisher_id,category,found_at,found_location,
                                            public_description,private_features,publication_status)
                VALUES (?,?,'电子产品','2026-01-01T00:00Z','教学楼','耳机','刻字ABC',?)
                """;
        jdbc.update(insertFound, UUID.randomUUID(), owner, "PUBLISHED");
        jdbc.update(insertFound, hidden, owner, "TAKEN_DOWN");
        mvc.perform(get(path).param("category","电子产品").param("location","教学"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].summary").value("耳机"))
                .andExpect(jsonPath("$.data.items[0].privateFeatures").doesNotExist());
        mvc.perform(get(path).param("keyword","刻字ABC")).andExpect(jsonPath("$.data.items").isEmpty());
        mvc.perform(get(path).param("keyword","%")).andExpect(jsonPath("$.data.total").value(1));
        mvc.perform(get(path).param("pageSize","1").param("sort","time,desc"))
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items[0].id").value(lost.toString()))
                .andExpect(jsonPath("$.data.items[0].version").doesNotExist());
        mvc.perform(get(path).param("page","3").param("pageSize","1"))
                .andExpect(jsonPath("$.data.items").isEmpty()).andExpect(jsonPath("$.data.total").value(2));
        mvc.perform(get(path).param("from","2026-01-02T00:00:00Z").param("type","found"))
                .andExpect(jsonPath("$.data.total").value(0));
        mvc.perform(get(path).param("pageSize","101")).andExpect(status().is(422));
        mvc.perform(get(path).param("category","未知分类")).andExpect(status().is(422));
        mvc.perform(get(path + "/" + hidden)).andExpect(status().isNotFound());
        String detail = path + "/" + lost;
        mvc.perform(get(detail)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.custody.state").value("NOT_RECEIVED"))
                .andExpect(jsonPath("$.data.custody.pickupLocation").doesNotExist())
                .andExpect(jsonPath("$.data.version").doesNotHaveJsonPath());
        mvc.perform(get(detail).session(signedIn("dev-admin")))
                .andExpect(jsonPath("$.data.version").doesNotHaveJsonPath());
        mvc.perform(get(detail).session(signedIn("dev-student")))
                .andExpect(header().string("Cache-Control", "private, no-store"))
                .andExpect(jsonPath("$.data.version").value(5));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void detailKeepsImageOrderAndDoesNotExposeTipImages() throws Exception {
        var user = UUID.fromString(id("dev-student"));
        var post = jdbc.queryForObject("""
                INSERT INTO lost_item_post(publisher_id,category,lost_at,lost_location,description)
                VALUES (?,'其他',now(),'教室','机房钥匙') RETURNING post_id
                """, UUID.class, user);
        var tip = jdbc.queryForObject("""
                INSERT INTO item_tip(lost_item_post_id,submitted_by,seen_at,seen_location,description)
                VALUES (?,?,now(),'教室','线索') RETURNING tip_id
                """, UUID.class, post, user);
        var files = List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        for (int i : List.of(1, 0, 2)) {
            jdbc.update("""
                    INSERT INTO file_object(file_id,owner_id,purpose,storage_key,mime_type,size_bytes,sha256_hex)
                    VALUES (?,?,'PUBLIC_IMAGE',?,'image/png',128,repeat('f',64))
                    """, files.get(i), user, files.get(i).toString());
            jdbc.update("INSERT INTO post_image(file_id,target_type,target_id,sort_order) VALUES (?,?,?,?)",
                    files.get(i), i == 2 ? "ITEM_TIP" : "LOST_POST", i == 2 ? tip : post, i);
        }
        mvc.perform(get(ROOT + "/public/items/" + post)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.images.length()").value(2))
                .andExpect(jsonPath("$.data.images[0]").value(files.get(0).toString()))
                .andExpect(jsonPath("$.data.images[1]").value(files.get(1).toString()));
        jdbc.update("UPDATE lost_item_post SET search_status='FOUND' WHERE post_id=?", post);
        mvc.perform(get(ROOT + "/public/items").param("keyword","机房钥匙"))
                .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void measuredSearchOnThousandPosts() throws Exception {
        jdbc.update("""
                INSERT INTO found_item_post(publisher_id,category,found_at,found_location,public_description)
                SELECT ?, '电子产品', now(), '图书馆', '检索样本-' || i
                  FROM generate_series(1,1000) i
                """, UUID.fromString(id("dev-student")));
        var latencies = new long[100];
        for (int i = 0; i < latencies.length; i++) {
            long start = System.nanoTime();
            mvc.perform(get(ROOT + "/public/items").param("keyword","检索样本-")
                    .param("page", String.valueOf(i % 50 + 1)).param("type","found")
                    .param("sort", i < 50 ? "updatedAt,desc" : "time,desc"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value(1000))
                    .andExpect(jsonPath("$.data.items.length()").value(20));
            latencies[i] = System.nanoTime() - start;
        }
        Arrays.sort(latencies);
        System.out.printf("M1-03 MockMvc 100 searches, 1000 posts, P95 %.2f ms%n", latencies[94] / 1e6);
        assertThat(latencies[94]).isLessThan(TimeUnit.SECONDS.toNanos(3));
    }
}
