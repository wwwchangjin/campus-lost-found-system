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

@SpringBootTest(properties = "DEV_PASSWORD=synthetic-test-only")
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
        jdbc.execute("TRUNCATE lost_post_history, post_image, file_object, item_tip, lost_item_post, found_item_post");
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
        String payload = SAMPLE.replace("}", ",\"images\":[\"" + image + "\"]}");
        var id = createdId(mvc.perform(withToken(post(LOST), user).content(payload)));
        mvc.perform(get(ROOT + "/public/items/" + id)).andExpect(jsonPath("$.data.images[0]").value(image.toString()));
        mvc.perform(get(path + "/content")).andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        mvc.perform(withToken(delete(path), user)).andExpect(status().isConflict());
        mvc.perform(withToken(post(LOST), user).content(payload)).andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM lost_item_post", Integer.class)).isOne();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM post_image", Integer.class)).isOne();
    }

    @Test
    void foundRegistrationDoesNotAutoPublishOrExposePrivateFields() throws Exception {
        var student = signedIn("dev-student");
        String endpoint = ROOT + "/found-posts";
        String input = """
                {"category":"电子产品","foundAt":"2025-01-02T00:00:00Z","foundLocation":"操场",
                 "publicDescription":"白色耳机","privateFeatures":"内侧刻字ABC"}
                """;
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
}
