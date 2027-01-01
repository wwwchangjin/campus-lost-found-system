package edu.campus.lostfound;

import java.util.ArrayList;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.util.ClassUtils;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {"spring.flyway.enabled=false", "spring.sql.init.mode=never", "DB_PASSWORD=unused"})
class FileRoutesTest {
    @MockitoBean DataSource database;

    @Test
    void oneControllerOwnsAllFileRoutes(
            @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings) {
        String unified = "edu.campus.lostfound.identity.FileController";
        String owner = ClassUtils.isPresent(unified, getClass().getClassLoader())
                ? unified : "edu.campus.lostfound.identity.StandaloneFileController";
        var registered = new ArrayList<String>();
        mappings.getHandlerMethods().forEach((mapping, handler) -> {
            for (var path : mapping.getPatternValues()) {
                if (path.equals("/api/v1/files") || path.startsWith("/api/v1/files/")) {
                    assertThat(handler.getBeanType().getName()).isEqualTo(owner);
                    assertThat(mapping.getMethodsCondition().getMethods()).hasSize(1);
                    registered.add(mapping.getMethodsCondition().getMethods().iterator().next() + " " + path);
                }
            }
        });
        assertThat(registered).containsExactlyInAnyOrder(
                "POST /api/v1/files", "GET /api/v1/files/{id}/content", "DELETE /api/v1/files/{id}");
    }
}
