package de.medmanagement;

import de.medmanagement.model.Drug;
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

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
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

        @Test
        @DisplayName("drug list colours follow the critical (8) and warning (14) thresholds")
        void drugListColoursFollowThresholds() {
            // given: 2 pills per day -> 7, 8, 13 and 14 days left
            given(userDataService.getDrugs("user")).willReturn(new ArrayList<>(List.of(
                    drugWithPills("A", 14), drugWithPills("B", 16), drugWithPills("C", 26), drugWithPills("D", 28))));

            assertThat(mvc.get().uri("/showDrugs"))
                    .hasStatusOk()
                    .model().containsEntry("color", new String[]{
                            "rgb(255,0,0)", "rgb(255,140,0)", "rgb(255,140,0)", "rgb(34,139,34)"});
        }

        private Drug drugWithPills(String name, int pills) {
            return new Drug(name, pills, new Date(), 1, 0, 1, false, 100, null, "user");
        }

        @Test
        @DisplayName("the change-count form offers a purchase date that defaults to today")
        void changeCountFormHasPurchaseDate() {
            given(userDataService.getDrug(1, "user")).willReturn(drug());

            assertThat(mvc.post().uri("/changeDrugCount").with(csrf()).param("id", "1"))
                    .hasStatusOk()
                    .hasViewName("changeDrugCountForm")
                    .bodyText()
                    .contains("type=\"date\"")
                    .contains("name=\"availableFrom\"")
                    .contains("value=\"" + LocalDate.now() + "\"");
        }

        @Test
        @DisplayName("submitting the change-count form passes the purchase date to the service")
        void changeCountPassesPurchaseDate() {
            assertThat(mvc.post().uri("/changeDrugCountForm").with(csrf())
                    .param("id", "1").param("count", "20")
                    .param("availableFrom", "2026-10-15").param("comment", "new package"))
                    .hasStatus3xxRedirection().hasRedirectedUrl("showDrugs");

            then(userDataService).should()
                    .changeDrugCount(1, 20, LocalDate.of(2026, 10, 15), "new package", "user");
        }

        @Test
        @DisplayName("an invalid purchase date shows the form again with an error message")
        void invalidPurchaseDateShowsError() {
            given(userDataService.getDrug(1, "user")).willReturn(drug());
            willThrow(new IllegalArgumentException("The date must not be in the future."))
                    .given(userDataService).changeDrugCount(anyInt(), anyInt(), any(), any(), anyString());

            assertThat(mvc.post().uri("/changeDrugCountForm").with(csrf())
                    .param("id", "1").param("count", "20").param("availableFrom", "2999-01-01"))
                    .hasStatusOk()
                    .hasViewName("changeDrugCountForm")
                    .bodyText().contains("The date must not be in the future.");
        }

        private Drug drug() {
            Drug drug = new Drug("MedA", 20, new Date(), 1, 0, 1, false, 20, null, "user");
            drug.setId(1);
            return drug;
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
