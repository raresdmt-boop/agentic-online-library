package ro.mycode.onlinelibrary.support;

import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

public final class AuthSupport {

    public static final String LIBRARIAN_EMAIL = "librarian@library.test";
    public static final String MEMBER_EMAIL = "member@library.test";
    public static final String MEMBER2_EMAIL = "member2@library.test";
    public static final String PASSWORD = "test-password-123";

    public String librarianToken() {
        return token(LIBRARIAN_EMAIL, PASSWORD);
    }

    public String memberToken() {
        return token(MEMBER_EMAIL, PASSWORD);
    }

    public String member2Token() {
        return token(MEMBER2_EMAIL, PASSWORD);
    }

    public String token(String email, String password) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "password");
        form.add("client_id", "online-library-cli");
        form.add("username", email);
        form.add("password", password);
        JsonNode response = RestClient.create().post()
                .uri(KeycloakTestContainer.issuerUri() + "/protocol/openid-connect/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(JsonNode.class);
        return response.path("access_token").asText();
    }

    public static String bearer(String token) {
        return "Bearer " + token;
    }
}
