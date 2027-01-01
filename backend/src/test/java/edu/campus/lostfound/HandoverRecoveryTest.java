package edu.campus.lostfound;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** A new Spring application and new login, with only the original PostgreSQL volume in common. */
class HandoverRecoveryTest {
    private static final String RECORD = "93000000-0000-4000-8000-000000000004";
    private static final String PATH = "/api/v1/custody-records/" + RECORD + "/handover";
    private static final String TOKEN = "X-CSRF-TOKEN";
    private static final String BODY = """
            {"claimId":null,"verificationMethod":"校园卡+特征核对","recipientChecked":true,"secondConfirm":true}
            """;

    @Test
    void committedHandoverSurvivesApplicationRestartAndFreshLogin() throws Exception {
        try (var db = new PostgreSQLContainer("postgres:17-alpine")) {
            db.start();
            String key = UUID.randomUUID().toString();
            JsonNode original;
            try (var first = start(db)) {
                original = submit(first, key);
            }
            try (var restarted = start(db)) {
                assertThat(submit(restarted, key)).isEqualTo(original);
                var jdbc = restarted.getBean(JdbcTemplate.class);
                var record = UUID.fromString(RECORD);
                assertThat(jdbc.queryForObject("SELECT count(*) FROM handover_record WHERE custody_record_id=?",
                        Integer.class, record)).isOne();
                assertThat(jdbc.queryForObject("SELECT count(*) FROM custody_event WHERE custody_record_id=? AND action='HANDOVER'",
                        Integer.class, record)).isOne();
                assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE target_id=? AND action='HANDOVER' AND result='SUCCESS'",
                        Integer.class, record)).isOne();
                assertThat(jdbc.queryForObject("SELECT version FROM custody_record WHERE record_id=?",
                        Integer.class, record)).isOne();
            }
        }
    }

    private ConfigurableApplicationContext start(PostgreSQLContainer db) {
        return new SpringApplicationBuilder(Application.class).profiles("local", "test").run(
                "--server.port=0", "--DEV_PASSWORD=synthetic-test-only",
                "--spring.datasource.url=" + db.getJdbcUrl(), "--spring.datasource.username=" + db.getUsername(),
                "--spring.datasource.password=" + db.getPassword());
    }

    private String csrf(MockMvc api, MockHttpSession session) throws Exception {
        return api.perform(get("/api/v1/auth/me").session(session)).andReturn().getResponse().getHeader(TOKEN);
    }

    private JsonNode submit(ConfigurableApplicationContext app, String key) throws Exception {
        var api = MockMvcBuilders.webAppContextSetup((WebApplicationContext) app)
                .addFilters(app.getBean(FilterChainProxy.class)).build();
        var session = new MockHttpSession();
        api.perform(post("/api/v1/auth/login").session(session).header(TOKEN, csrf(api, session))
                .contentType("application/json").content("""
                        {"identity":"dev-staff","credential":"synthetic-test-only"}
                        """)).andExpect(status().isOk());
        var result = api.perform(post(PATH).session(session).header(TOKEN, csrf(api, session))
                        .header("Idempotency-Key", key).contentType("application/json").content(BODY))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.status").value("CLAIMED"))
                .andExpect(jsonPath("$.data.custodyRecordId").value(RECORD))
                .andExpect(jsonPath("$.data.handoverId").isNotEmpty()).andExpect(jsonPath("$.data.handedOverAt").isNotEmpty())
                .andReturn().getResponse();
        return app.getBean(ObjectMapper.class).readTree(result.getContentAsByteArray()).get("data");
    }
}
