package ro.mycode.onlinelibrary.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import ro.mycode.onlinelibrary.TestcontainersConfiguration;
import ro.mycode.onlinelibrary.support.AuthSupport;
import ro.mycode.onlinelibrary.support.FixedClockConfiguration;
import ro.mycode.onlinelibrary.support.KeycloakTestContainer;
import tools.jackson.databind.JsonNode;

/**
 * F3b: a new account gets MEMBER through the realm default role. A self-registered account goes through the same
 * default-role assignment as one created by an admin, so accounts are created through the Keycloak admin API here;
 * the registration form itself is only checked by hand.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, FixedClockConfiguration.class})
@DisplayName("F3b default role: new accounts")
class DefaultRoleIT {

    private static final String REALM = "online-library";
    private static final String DEFAULT_ROLE = "default-roles-online-library";
    private static final String NEW_ACCOUNT_PASSWORD = "new-account-pass-123";

    private static String adminBase;
    private static String adminToken;

    @Autowired
    private MockMvc mockMvc;

    @BeforeAll
    static void loginAsKeycloakAdmin() {
        KeycloakTestContainer.ensureStarted();
        adminBase = KeycloakTestContainer.baseUri() + "/admin/realms/" + REALM;
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "password");
        form.add("client_id", "admin-cli");
        form.add("username", "admin");
        form.add("password", "admin");
        adminToken = RestClient.create().post()
                .uri(KeycloakTestContainer.baseUri() + "/realms/master/protocol/openid-connect/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(JsonNode.class)
                .path("access_token").asText();
    }

    @Test
    @DisplayName("an account created with no role receives MEMBER from the default role")
    void newAccountReceivesMember() throws Exception {
        // Arrange
        String email = createAccount();

        // Act + Assert
        mockMvc.perform(get("/api/users/me").header("Authorization", AuthSupport.bearer(tokenOf(email))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.roles").value(Matchers.contains("MEMBER")))
                .andExpect(jsonPath("$.authorities")
                        .value(Matchers.containsInAnyOrder("LOAN_CREATE", "LOAN_READ_OWN")));
    }

    @Test
    @DisplayName("a LIBRARIAN keeps MEMBER until the default role is removed, then has only LIBRARIAN")
    void librarianHasOnlyLibrarianOnceTheDefaultRoleIsRemoved() throws Exception {
        // Arrange: what create-user.sh does for a LIBRARIAN: add-roles, then remove-roles of the default role
        String email = createAccount();
        String userId = userId(email);
        addRealmRole(userId, "LIBRARIAN");

        // Assert: before the removal the trap from FEATURES.md is real
        mockMvc.perform(get("/api/users/me").header("Authorization", AuthSupport.bearer(tokenOf(email))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles").value(Matchers.containsInAnyOrder("MEMBER", "LIBRARIAN")));

        // Act
        removeRealmRole(userId, DEFAULT_ROLE);
        removeRealmRole(userId, DEFAULT_ROLE); // rerun: removing it again is harmless

        // Assert
        mockMvc.perform(get("/api/users/me").header("Authorization", AuthSupport.bearer(tokenOf(email))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles").value(Matchers.contains("LIBRARIAN")))
                .andExpect(jsonPath("$.authorities").value(Matchers.containsInAnyOrder(
                        "BOOK_WRITE", "AUTHOR_WRITE", "LOAN_READ_ALL", "LOAN_MANAGE")));
    }

    private String createAccount() {
        String email = "new-" + UUID.randomUUID() + "@library.test";
        RestClient.create().post()
                .uri(adminBase + "/users")
                .headers(headers -> headers.setBearerAuth(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("username", email, "email", email, "emailVerified", true, "enabled", true,
                        "firstName", "Cont", "lastName", "Nou",
                        "credentials", List.of(Map.of("type", "password", "value", NEW_ACCOUNT_PASSWORD,
                                "temporary", false))))
                .retrieve()
                .toBodilessEntity();
        return email;
    }

    private String tokenOf(String email) {
        return new AuthSupport().token(email, NEW_ACCOUNT_PASSWORD);
    }

    private String userId(String email) {
        return RestClient.create().get()
                .uri(adminBase + "/users?email={email}&exact=true", email)
                .headers(headers -> headers.setBearerAuth(adminToken))
                .retrieve()
                .body(JsonNode.class)
                .path(0).path("id").asText();
    }

    private JsonNode roleRepresentation(String role) {
        return RestClient.create().get()
                .uri(adminBase + "/roles/{role}", role)
                .headers(headers -> headers.setBearerAuth(adminToken))
                .retrieve()
                .body(JsonNode.class);
    }

    private void addRealmRole(String userId, String role) {
        RestClient.create().post()
                .uri(adminBase + "/users/{id}/role-mappings/realm", userId)
                .headers(headers -> headers.setBearerAuth(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .body(List.of(roleRepresentation(role)))
                .retrieve()
                .toBodilessEntity();
    }

    private void removeRealmRole(String userId, String role) {
        RestClient.create().method(HttpMethod.DELETE)
                .uri(adminBase + "/users/{id}/role-mappings/realm", userId)
                .headers(headers -> headers.setBearerAuth(adminToken))
                .contentType(MediaType.APPLICATION_JSON)
                .body(List.of(roleRepresentation(role)))
                .retrieve()
                .toBodilessEntity();
    }
}
