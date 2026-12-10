package ro.mycode.onlinelibrary.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import ro.mycode.onlinelibrary.support.JwtFixtures;

class KeycloakJwtAuthenticationConverterTest {

    private final KeycloakJwtAuthenticationConverter converter = new KeycloakJwtAuthenticationConverter();

    @Test
    void memberRoleGrantsOnlyLoanPermissionsOfAMember() {
        // Arrange
        Jwt jwt = JwtFixtures.jwt("sub-1", "member@library.test", "Membru Unu",
                List.of("MEMBER", "offline_access", "default-roles-online-library"));

        // Act
        JwtAuthenticationToken authentication = (JwtAuthenticationToken) converter.convert(jwt);

        // Assert
        assertThat(authentication.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("LOAN_CREATE", "LOAN_READ_OWN");
        assertThat(authentication.getName()).isEqualTo("sub-1");
    }

    @Test
    void librarianRoleGrantsExactlyTheLibrarianPermissionsAndNoMemberOnes() {
        // Arrange
        Jwt jwt = JwtFixtures.jwt("sub-2", "librarian@library.test", "Biblio Test", List.of("LIBRARIAN"));

        // Act
        JwtAuthenticationToken authentication = (JwtAuthenticationToken) converter.convert(jwt);

        // Assert
        assertThat(authentication.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("BOOK_WRITE", "AUTHOR_WRITE", "LOAN_READ_ALL", "LOAN_MANAGE");
    }

    @Test
    void bothRolesGrantTheUnionOfTheirPermissions() {
        // Arrange
        Jwt jwt = JwtFixtures.jwt("sub-3", "both@library.test", "Ambele Roluri", List.of("MEMBER", "LIBRARIAN"));

        // Act
        JwtAuthenticationToken authentication = (JwtAuthenticationToken) converter.convert(jwt);

        // Assert
        assertThat(authentication.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("LOAN_CREATE", "LOAN_READ_OWN", "BOOK_WRITE", "AUTHOR_WRITE",
                        "LOAN_READ_ALL", "LOAN_MANAGE");
    }

    @Test
    void tokenWithoutRealmAccessGrantsNothing() {
        // Arrange
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "RS256").subject("sub-4").build();

        // Act
        JwtAuthenticationToken authentication = (JwtAuthenticationToken) converter.convert(jwt);

        // Assert
        assertThat(authentication.getAuthorities()).isEmpty();
        assertThat(authentication.getName()).isEqualTo("sub-4");
    }

    @Test
    void unknownRolesAreIgnored() {
        // Arrange
        Jwt jwt = JwtFixtures.jwt("sub-5", "x@library.test", "X",
                List.of("uma_authorization", "SOMETHING", "member", "ADMIN"));

        // Act
        JwtAuthenticationToken authentication = (JwtAuthenticationToken) converter.convert(jwt);

        // Assert
        assertThat(authentication.getAuthorities()).isEmpty();
    }

    @Test
    void rolesClaimOfAnotherTypeGrantsNothing() {
        // Arrange
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "RS256").subject("sub-6")
                .claim("realm_access", Map.of("roles", "LIBRARIAN")).build();

        // Act
        JwtAuthenticationToken authentication = (JwtAuthenticationToken) converter.convert(jwt);

        // Assert
        assertThat(authentication.getAuthorities()).isEmpty();
    }
}
