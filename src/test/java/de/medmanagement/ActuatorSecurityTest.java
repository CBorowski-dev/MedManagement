package de.medmanagement;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

/**
 * Verifies the Actuator access rules from {@link WebSecurityConfig}.
 * <p>
 * Runs the full application against an in-memory H2 database. All endpoints are
 * deliberately exposed (worst-case configuration) so that the security rules,
 * not the exposure settings, are what is being tested.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:actuator-test;MODE=MySQL",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=classpath:org/springframework/session/jdbc/schema-h2.sql",
        "spring.batch.job.enabled=false",
        "cron.expression.check_drug_status=-",
        "cron.expression.check_drug_consumption=-",
        "perform.job.check_drug_status=false",
        "perform.job.check_drug_consumption=false",
        "management.endpoints.web.exposure.include=*",
        "management.endpoint.shutdown.enabled=true",
        // A mail sender bean is required by EmailServiceImpl; no SMTP server is contacted in these tests.
        // A DOWN mail indicator would turn /health into 503, so it is disabled.
        "spring.mail.host=localhost",
        "management.health.mail.enabled=false"
})
@DisplayName("Actuator access rules")
class ActuatorSecurityTest {

    @Autowired
    private MockMvcTester mvc;

    @Nested
    @DisplayName("when not logged in")
    class Anonymous {

        @Test
        @DisplayName("health is publicly accessible")
        void healthIsPublic() {
            assertThat(mvc.get().uri("/actuator/health")).hasStatusOk();
        }

        @ParameterizedTest(name = "{0} redirects to login")
        @ValueSource(strings = {"/actuator", "/actuator/env", "/actuator/beans"})
        @DisplayName("other endpoints redirect to the login page")
        void otherEndpointsRedirectToLogin(String path) {
            assertThat(mvc.get().uri(path))
                    .hasStatus3xxRedirection().hasRedirectedUrl("http://localhost/login");
        }
    }

    @Nested
    @DisplayName("as a regular USER")
    @WithMockUser(username = "user", roles = "USER")
    class AsUser {

        @ParameterizedTest(name = "GET {0} is forbidden")
        @ValueSource(strings = {"/actuator", "/actuator/env", "/actuator/beans", "/actuator/configprops", "/actuator/loggers"})
        @DisplayName("sensitive endpoints are forbidden")
        void sensitiveEndpointsAreForbidden(String path) {
            assertThat(mvc.get().uri(path)).hasStatus(HttpStatus.FORBIDDEN);
        }

        @Test
        @DisplayName("POST /actuator/shutdown is forbidden")
        void shutdownIsForbidden() {
            assertThat(mvc.post().uri("/actuator/shutdown").with(csrf())).hasStatus(HttpStatus.FORBIDDEN);
        }
    }

    @Nested
    @DisplayName("as an ADMIN")
    @WithMockUser(username = "admin", roles = "ADMIN")
    class AsAdmin {

        @ParameterizedTest(name = "GET {0} is allowed")
        @ValueSource(strings = {"/actuator", "/actuator/beans"})
        @DisplayName("endpoints are accessible")
        void endpointsAreAccessible(String path) {
            assertThat(mvc.get().uri(path)).hasStatusOk();
        }
    }
}
