package edu.campus.lostfound;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "DEV_PASSWORD=synthetic-test-only")
@ActiveProfiles("local")
class FoundAutoPublishTest {
    static final PostgreSQLContainer DB = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        DB.start();
        properties.add("spring.datasource.url", DB::getJdbcUrl);
        properties.add("spring.datasource.username", DB::getUsername);
        properties.add("spring.datasource.password", DB::getPassword);
    }

    @Autowired ObjectMapper json;

    @Test
    void onlySafeTextIsPublishedInLocalProfile(@Autowired WebApplicationContext web,
                                                         @Autowired FilterChainProxy security) throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(web).addFilters(security).build();
        var user = new MockHttpSession();
        String token = mvc.perform(get(ApplicationTest.ME).session(user)).andReturn().getResponse()
                .getHeader(ApplicationTest.TOKEN);
        mvc.perform(post("/api/v1/auth/login").session(user).header(ApplicationTest.TOKEN, token)
                .contentType("application/json").content(json.writeValueAsString(Map.of(
                        "identity","dev-student","credential","synthetic-test-only")))).andExpect(status().isOk());
        token = mvc.perform(get(ApplicationTest.ME).session(user)).andReturn().getResponse()
                .getHeader(ApplicationTest.TOKEN);
        String items = "/api/v1/public/items";
        String endpoint = "/api/v1/found-posts";
        String input = json.writeValueAsString(Map.of("category","生活用品","foundAt","2025-01-02T00:00:00Z",
                "foundLocation","操场","publicDescription","银色水杯","privateFeatures","内侧有蓝色标记、刻有星形"));
        for (String invalid : new String[]{
                input.replace("银色水杯","刻有星形"), input.replace("银色水杯","有蓝色标记"),
                input.replace("银色水杯","刻 有 星 形"), input.replace("操场","蓝色标记"),
                input.replace("操场","123").replace("银色水杯","456"),
                input.replace("银色水杯","000000000000000000"), input.replace("刻有星形","学号1234567")}) {
            mvc.perform(post(endpoint).session(user).header(ApplicationTest.TOKEN, token)
                    .contentType("application/json").content(invalid))
                    .andExpect(status().is(422)).andExpect(jsonPath("$.code").value("SENSITIVE_CONTENT"));
        }
        var result = mvc.perform(post(endpoint).session(user).header(ApplicationTest.TOKEN, token)
                .contentType("application/json").content(input))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.data.publicPreview.summary").value("银色水杯"));
        String response = result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(response).doesNotContain("刻有星形", "蓝色标记", "privateFeatures");
        String id = json.readTree(response).path("data").path("id").asString();
        var detail = mvc.perform(get(items + "/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.custody.state").value("NOT_RECEIVED"))
                .andExpect(jsonPath("$.data.summary").value("银色水杯"));
        assertThat(detail.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8))
                .doesNotContain("刻有星形", "蓝色标记", "privateFeatures");
        mvc.perform(get(items).param("keyword", "刻有星形")).andExpect(jsonPath("$.data.total").value(0));
        var jdbc = web.getBean(org.springframework.jdbc.core.JdbcTemplate.class);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM found_item_post", Integer.class)).isOne();
        mvc.perform(get(items)).andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].summary").value("银色水杯"));
    }
}
