package de.medmanagement;

import de.medmanagement.model.UserDataService;
import de.medmanagement.rights.Role;
import de.medmanagement.rights.RolesRepository;
import de.medmanagement.rights.User;
import de.medmanagement.rights.UsersRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

@WebMvcTest(MainController.class)
@Import(WebSecurityConfig.class)
@DisplayName("MainController access rules for user management")
class MainControllerTest {

    private static final String USER_MANAGEMENT_ROUTES = """
            GET,  /showUsers
            GET,  /createUser
            POST, /createUser
            POST, /editUser
            POST, /editUserForm
            POST, /deleteUser
            """;

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private UserDataService userDataService;

    @MockitoBean
    private UsersRepository usersRepository;

    @MockitoBean
    private RolesRepository rolesRepository;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @Nested
    @DisplayName("as a regular USER")
    @WithMockUser(username = "user", roles = "USER")
    class AsUser {

        @ParameterizedTest(name = "{0} {1} is forbidden")
        @CsvSource(textBlock = USER_MANAGEMENT_ROUTES)
        @DisplayName("user-management routes are forbidden")
        void userManagementRoutesAreForbidden(HttpMethod method, String path) {
            assertThat(mvc.method(method).uri(path).param("id", "1").with(csrf()))
                    .hasStatus(HttpStatus.FORBIDDEN);
        }

        @Test
        @DisplayName("own drug list is still accessible")
        void drugListIsAccessible() {
            assertThat(mvc.get().uri("/showDrugs")).hasStatusOk();
        }
    }

    @Nested
    @DisplayName("as an ADMIN")
    @WithMockUser(username = "admin", roles = "ADMIN")
    class AsAdmin {

        @BeforeEach
        void givenExistingUser() {
            User existing = new User("Udo", "User", "u@example.org", "user", "hash",
                    "Street 1\nCity", "1", false, false, false, false);
            existing.addRole(new Role("USER"));
            given(usersRepository.findById(1)).willReturn(Optional.of(existing));
            given(usersRepository.findAll()).willReturn(List.of(existing));
        }

        @Test
        @DisplayName("GET /showUsers renders the user list")
        void showUsers() {
            assertThat(mvc.get().uri("/showUsers")).hasStatusOk().hasViewName("showUsers");
        }

        @Test
        @DisplayName("GET /createUser renders the create form")
        void createUserForm() {
            assertThat(mvc.get().uri("/createUser")).hasStatusOk().hasViewName("createUserForm");
        }

        @Test
        @DisplayName("POST /createUser redirects to the user list")
        void createUserSubmit() {
            assertThat(mvc.post().uri("/createUser").with(csrf())
                    .param("name", "new").param("password", "secret").param("rolename", "USER"))
                    .hasStatus3xxRedirection().hasRedirectedUrl("showUsers");
        }

        @Test
        @DisplayName("POST /editUser renders the edit form")
        void editUser() {
            assertThat(mvc.post().uri("/editUser").with(csrf()).param("id", "1"))
                    .hasStatusOk().hasViewName("editUserForm");
        }

        @Test
        @DisplayName("POST /editUserForm redirects to the user list")
        void editUserSubmit() {
            assertThat(mvc.post().uri("/editUserForm").with(csrf()).param("id", "1").param("name", "user"))
                    .hasStatus3xxRedirection().hasRedirectedUrl("showUsers");
        }

        @Test
        @DisplayName("POST /deleteUser redirects to the user list")
        void deleteUser() {
            assertThat(mvc.post().uri("/deleteUser").with(csrf()).param("id", "1"))
                    .hasStatus3xxRedirection().hasRedirectedUrl("showUsers");
        }
    }

    @Nested
    @DisplayName("when not logged in")
    class Anonymous {

        @ParameterizedTest(name = "{0} {1} redirects to login")
        @CsvSource(textBlock = USER_MANAGEMENT_ROUTES)
        @DisplayName("user-management routes redirect to the login page")
        void userManagementRoutesRedirectToLogin(HttpMethod method, String path) {
            assertThat(mvc.method(method).uri(path).param("id", "1").with(csrf()))
                    .hasStatus3xxRedirection().hasRedirectedUrl("http://localhost/login");
        }
    }
}
