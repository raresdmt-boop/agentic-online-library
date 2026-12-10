package ro.mycode.onlinelibrary.users.mapper;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import ro.mycode.onlinelibrary.security.KeycloakRoles;
import ro.mycode.onlinelibrary.users.dto.UserResponse;
import ro.mycode.onlinelibrary.users.model.CurrentUser;
import ro.mycode.onlinelibrary.users.model.Permission;
import ro.mycode.onlinelibrary.users.model.Role;

public final class UserMapper {

    private UserMapper() {
    }

    public static UserResponse toResponse(JwtAuthenticationToken authentication) {
        CurrentUser user = CurrentUser.from(authentication.getToken());
        Set<String> permissions = Arrays.stream(Permission.values()).map(Permission::name).collect(Collectors.toSet());
        List<String> authorities = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(permissions::contains)
                .toList();
        List<String> roles = KeycloakRoles.from(authentication.getToken()).stream().map(Role::name).toList();
        return new UserResponse(user.id(), user.email(), user.fullName(), roles, authorities);
    }
}
