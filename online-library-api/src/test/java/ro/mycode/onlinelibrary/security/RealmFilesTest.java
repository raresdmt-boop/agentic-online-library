package ro.mycode.onlinelibrary.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

@DisplayName("Realm files (ops realm imported in development, test realm imported by Testcontainers)")
class RealmFilesTest {

    private static final Path OPS_REALM = Path.of("..", "online-library-ops", "keycloak", "online-library-realm.json");
    private static final Path TEST_REALM = Path.of("src", "test", "resources", "keycloak",
            "online-library-test-realm.json");
    private static final String DEFAULT_ROLE = "default-roles-online-library";

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    @DisplayName("the ops realm allows self-registration")
    void opsRealmAllowsRegistration() throws IOException {
        assertThat(read(OPS_REALM).path("registrationAllowed").asBoolean(false)).isTrue();
    }

    @Test
    @DisplayName("MEMBER, and only MEMBER among the library roles, is in the default role composite")
    void memberIsTheOnlyLibraryRoleInTheDefaultComposite() throws IOException {
        List<String> composite = defaultCompositeRealmRoles(read(OPS_REALM));

        assertThat(composite).contains("MEMBER", "offline_access", "uma_authorization");
        assertThat(composite).doesNotContain("LIBRARIAN");
        assertThat(read(OPS_REALM).path("defaultRole").path("name").asString()).isEqualTo(DEFAULT_ROLE);
    }

    @Test
    @DisplayName("the ops realm has no users and no credentials")
    void opsRealmHasNoUsersAndNoCredentials() throws IOException {
        String content = Files.readString(OPS_REALM);

        assertThat(read(OPS_REALM).has("users")).isFalse();
        assertThat(content).doesNotContain("\"credentials\"");
    }

    @Test
    @DisplayName("the test realm differs from the ops realm only by its users")
    void testRealmIsTheOpsRealmPlusUsers() throws IOException {
        ObjectNode testRealm = (ObjectNode) read(TEST_REALM);
        assertThat(testRealm.path("users").size()).isGreaterThanOrEqualTo(3);
        assertThat(Files.readString(TEST_REALM)).contains("\"credentials\"");

        testRealm.remove("users");

        assertThat(testRealm).isEqualTo(read(OPS_REALM));
    }

    private JsonNode read(Path path) throws IOException {
        return mapper.readTree(Files.readString(path));
    }

    private List<String> defaultCompositeRealmRoles(JsonNode realm) {
        List<String> names = new ArrayList<>();
        for (JsonNode role : realm.path("roles").path("realm")) {
            if (DEFAULT_ROLE.equals(role.path("name").asString())) {
                role.path("composites").path("realm").forEach(name -> names.add(name.asString()));
            }
        }
        return names;
    }
}
