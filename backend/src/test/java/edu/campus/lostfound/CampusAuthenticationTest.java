package edu.campus.lostfound;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Non-local profile, with only the audit table provisioned in a fresh PostgreSQL instance.
// Even a valid development password must never authenticate through IF-01.
@ActiveProfiles("campus-test")
@SpringBootTest(properties = {"DEV_PASSWORD=synthetic-test-only", "spring.flyway.enabled=false"})
class CampusAuthenticationTest {
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry config) {
        DB.start();
        config.add("spring.datasource.url", DB::getJdbcUrl);
        config.add("spring.datasource.username", DB::getUsername);
        config.add("spring.datasource.password", DB::getPassword);
    }

    @Test
    void noFallbackAndNoAuthenticatedSession(@Autowired WebApplicationContext web,
            @Autowired FilterChainProxy security, @Autowired JdbcTemplate jdbc) throws Exception {
        jdbc.execute("""
                CREATE TABLE audit_log(log_id uuid PRIMARY KEY, actor_id uuid, action text,
                  target_type text, target_id uuid, result text, detail jsonb, occurred_at timestamptz)
                """);
        var mvc = MockMvcBuilders.webAppContextSetup(web).addFilters(security).build();
        var session = new MockHttpSession();
        var me = "/api/v1/auth/me";
        var token = "X-CSRF-TOKEN";
        var csrf = mvc.perform(get(me).session(session)).andExpect(status().isUnauthorized())
                .andReturn().getResponse().getHeader(token);
        mvc.perform(post("/api/v1/auth/login").session(session).header(token, csrf)
                .contentType("application/json").content("""
                        {"identity":"dev-admin","credential":"synthetic-test-only"}
                        """))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("DEPENDENCY_UNAVAILABLE"))
                .andExpect(jsonPath("$.data").doesNotExist());
        mvc.perform(get(me).session(session)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/admin/users").session(session)).andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM audit_log WHERE action='SYSTEM_AUTH_UNAVAILABLE'
                    AND result='FAILURE' AND actor_id IS NULL AND detail='{}'::jsonb
                """, Integer.class)).isOne();
    }
}
