package ro.mycode.onlinelibrary.users.model;

import org.springframework.security.oauth2.jwt.Jwt;

public record CurrentUser(String id, String email, String fullName) {

    public static CurrentUser from(Jwt jwt) {
        String email = jwt.getClaimAsString("email");
        String name = jwt.getClaimAsString("name");
        return new CurrentUser(jwt.getSubject(), email, name == null || name.isBlank() ? email : name);
    }
}
