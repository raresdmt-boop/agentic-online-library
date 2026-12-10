package ro.mycode.onlinelibrary.security;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.springframework.security.oauth2.jwt.Jwt;
import ro.mycode.onlinelibrary.users.model.Role;

public final class KeycloakRoles {

    private KeycloakRoles() {
    }

    public static List<Role> from(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        if (realmAccess == null || !(realmAccess.get("roles") instanceof List<?> names)) {
            return List.of();
        }
        return Arrays.stream(Role.values())
                .filter(role -> names.contains(role.name()))
                .toList();
    }
}
