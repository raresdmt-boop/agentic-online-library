package ro.mycode.onlinelibrary.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import ro.mycode.onlinelibrary.TestcontainersConfiguration;
import ro.mycode.onlinelibrary.authors.AuthorFixtures;
import ro.mycode.onlinelibrary.authors.model.Author;
import ro.mycode.onlinelibrary.authors.repository.AuthorRepository;
import ro.mycode.onlinelibrary.books.BookFixtures;
import ro.mycode.onlinelibrary.books.model.Book;
import ro.mycode.onlinelibrary.books.repository.BookRepository;
import ro.mycode.onlinelibrary.support.AuthSupport;
import ro.mycode.onlinelibrary.support.FixedClockConfiguration;
import ro.mycode.onlinelibrary.support.KeycloakTestContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, FixedClockConfiguration.class})
class SecurityIT {

    private static final AuthSupport AUTH = new AuthSupport();
    private static String librarianToken;
    private static String memberToken;
    private static String member2Token;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private AuthorRepository authorRepository;

    private Author rebreanu;
    private Author slavici;
    private Book ion;

    enum Write {
        CREATE_BOOK(201),
        UPDATE_BOOK(200),
        DELETE_BOOK(204),
        CREATE_AUTHOR(201),
        UPDATE_AUTHOR(200),
        DELETE_AUTHOR(204);

        final int successStatus;

        Write(int successStatus) {
            this.successStatus = successStatus;
        }
    }

    @BeforeAll
    static void loginRealUsers() {
        KeycloakTestContainer.ensureStarted();
        librarianToken = AUTH.librarianToken();
        memberToken = AUTH.memberToken();
        member2Token = AUTH.member2Token();
    }

    @BeforeEach
    void prepareDatabase() {
        cleanDatabase();
        rebreanu = authorRepository.save(AuthorFixtures.rebreanu(null));
        slavici = authorRepository.save(AuthorFixtures.slavici(null));
        Book book = BookFixtures.ion(null);
        book.setAuthors(new LinkedHashSet<>(List.of(rebreanu)));
        ion = bookRepository.save(book);
    }

    @AfterEach
    void cleanDatabase() {
        bookRepository.deleteAll();
        authorRepository.deleteAll();
    }

    @ParameterizedTest
    @EnumSource(Write.class)
    void writesWithoutTokenReturn401AndChangeNothing(Write write) throws Exception {
        // Arrange
        String before = databaseState();

        // Act + Assert
        mockMvc.perform(request(write))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.detail").exists());
        assertThat(databaseState()).isEqualTo(before);
    }

    @ParameterizedTest
    @EnumSource(Write.class)
    void writesWithTokenSignedByAnotherKeyReturn401AndChangeNothing(Write write) throws Exception {
        // Arrange
        String before = databaseState();
        String forged = forgedToken(KeycloakTestContainer.issuerUri(), List.of("LIBRARIAN"));

        // Act + Assert
        mockMvc.perform(request(write).header("Authorization", AuthSupport.bearer(forged)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
        assertThat(databaseState()).isEqualTo(before);
    }

    @Test
    void meWithoutTokenReturns401AsProblemJson() throws Exception {
        // Act + Assert
        mockMvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Unauthorized"));
    }

    @Test
    void meWithGarbageTokenReturns401() throws Exception {
        // Act + Assert
        mockMvc.perform(get("/api/users/me").header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void meWithTokenSignedByAnotherKeyReturns401() throws Exception {
        // Arrange
        String forged = forgedToken(KeycloakTestContainer.issuerUri(), List.of("MEMBER"));

        // Act + Assert
        mockMvc.perform(get("/api/users/me").header("Authorization", AuthSupport.bearer(forged)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void publicReadsWithGarbageTokenReturn401() throws Exception {
        // Act + Assert
        for (String path : List.of("/api/books", "/api/books/" + ion.getId(), "/api/authors",
                "/api/authors/" + rebreanu.getId())) {
            mockMvc.perform(get(path).header("Authorization", "Bearer abc"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.status").value(401));
        }
    }

    @Test
    void publicReadsWithTokenSignedByAnotherKeyReturn401() throws Exception {
        // Arrange
        String forged = forgedToken(KeycloakTestContainer.issuerUri(), List.of("LIBRARIAN"));

        // Act + Assert
        mockMvc.perform(get("/api/books").header("Authorization", AuthSupport.bearer(forged)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/authors").header("Authorization", AuthSupport.bearer(forged)))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @EnumSource(Write.class)
    void memberOnWritesReturns403AsProblemJsonAndChangesNothing(Write write) throws Exception {
        // Arrange
        String before = databaseState();

        // Act + Assert
        mockMvc.perform(request(write).header("Authorization", AuthSupport.bearer(memberToken)))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.title").value("Forbidden"))
                .andExpect(jsonPath("$.detail").exists());
        assertThat(databaseState()).isEqualTo(before);
    }

    @ParameterizedTest
    @EnumSource(Write.class)
    void anotherMemberOnWritesReturns403AndChangesNothing(Write write) throws Exception {
        // Arrange
        String before = databaseState();

        // Act + Assert
        mockMvc.perform(request(write).header("Authorization", AuthSupport.bearer(member2Token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
        assertThat(databaseState()).isEqualTo(before);
    }

    @Test
    void memberOnWriteOfAMissingResourceStillReturns403NotTheResourceError() throws Exception {
        // Act + Assert
        mockMvc.perform(delete("/api/books/999999").header("Authorization", AuthSupport.bearer(memberToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/authors/999999").header("Authorization", AuthSupport.bearer(memberToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"fullName\": \"X Y\"}"))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @EnumSource(Write.class)
    void librarianOnWritesSucceedsWithTheContractStatus(Write write) throws Exception {
        // Arrange
        String before = databaseState();

        // Act + Assert
        mockMvc.perform(request(write).header("Authorization", AuthSupport.bearer(librarianToken)))
                .andExpect(status().is(write.successStatus));
        assertThat(databaseState()).isNotEqualTo(before);
        switch (write) {
            case CREATE_BOOK -> assertThat(bookRepository.count()).isEqualTo(2);
            case UPDATE_BOOK -> assertThat(bookRepository.findById(ion.getId()).orElseThrow().getTitle())
                    .isEqualTo("Ion, editia a doua");
            case DELETE_BOOK -> assertThat(bookRepository.findById(ion.getId())).isEmpty();
            case CREATE_AUTHOR -> assertThat(authorRepository.count()).isEqualTo(3);
            case UPDATE_AUTHOR -> assertThat(authorRepository.findById(slavici.getId()).orElseThrow().getFullName())
                    .isEqualTo("Ioan Slavici Jr");
            case DELETE_AUTHOR -> assertThat(authorRepository.findById(slavici.getId())).isEmpty();
        }
    }

    @Test
    void publicReadsReturn200WithoutTokenAndWithEveryRole() throws Exception {
        // Arrange
        List<String> tokens = new java.util.ArrayList<>();
        tokens.add(null);
        tokens.add(memberToken);
        tokens.add(librarianToken);

        // Act + Assert
        for (String token : tokens) {
            for (String path : List.of("/api/books", "/api/books/" + ion.getId(), "/api/authors",
                    "/api/authors/" + rebreanu.getId())) {
                MockHttpServletRequestBuilder request = get(path);
                if (token != null) {
                    request.header("Authorization", AuthSupport.bearer(token));
                }
                mockMvc.perform(request).andExpect(status().isOk());
            }
        }
    }

    @Test
    void healthAndApiDocsStayPublic() throws Exception {
        // Act + Assert
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
        mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }

    @Test
    void meReturnsMemberFromRealTokenWithMemberPermissionsOnly() throws Exception {
        // Act + Assert
        mockMvc.perform(get("/api/users/me").header("Authorization", AuthSupport.bearer(memberToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(Matchers.matchesPattern("[0-9a-f-]{36}")))
                .andExpect(jsonPath("$.email").value(AuthSupport.MEMBER_EMAIL))
                .andExpect(jsonPath("$.fullName").value("Membru Unu"))
                .andExpect(jsonPath("$.roles").value(Matchers.contains("MEMBER")))
                .andExpect(jsonPath("$.authorities")
                        .value(Matchers.containsInAnyOrder("LOAN_CREATE", "LOAN_READ_OWN")));
    }

    @Test
    void meReturnsLibrarianWithLibrarianPermissionsOnly() throws Exception {
        // Act + Assert
        mockMvc.perform(get("/api/users/me").header("Authorization", AuthSupport.bearer(librarianToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(AuthSupport.LIBRARIAN_EMAIL))
                .andExpect(jsonPath("$.fullName").value("Biblio Test"))
                .andExpect(jsonPath("$.roles").value(Matchers.contains("LIBRARIAN")))
                .andExpect(jsonPath("$.authorities").value(Matchers.containsInAnyOrder(
                        "BOOK_WRITE", "AUTHOR_WRITE", "LOAN_READ_ALL", "LOAN_MANAGE")));
    }

    @Test
    void meForTwoMembersReturnsTheirOwnDistinctIdentity() throws Exception {
        // Act
        String member = mockMvc.perform(get("/api/users/me")
                        .header("Authorization", AuthSupport.bearer(memberToken)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String member2 = mockMvc.perform(get("/api/users/me")
                        .header("Authorization", AuthSupport.bearer(member2Token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(AuthSupport.MEMBER2_EMAIL))
                .andExpect(jsonPath("$.roles").value(Matchers.contains("MEMBER")))
                .andReturn().getResponse().getContentAsString();

        // Assert
        assertThat(member).isNotEqualTo(member2);
    }

    @Test
    void registerRouteDoesNotExist() throws Exception {
        // Act + Assert
        mockMvc.perform(post("/api/auth/register").header("Authorization", AuthSupport.bearer(librarianToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"x@library.test\", \"password\": \"password-123\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void methodsOutsideTheContractOnPublicPathsAreNotPublic() throws Exception {
        // Act + Assert
        mockMvc.perform(patch("/api/books/" + ion.getId()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    private MockHttpServletRequestBuilder request(Write write) {
        String bookJson = """
                {"isbn": "9789734698765", "title": "Mara", "publishedYear": 1906, "totalCopies": 2, "authorIds": [%d]}
                """.formatted(slavici.getId());
        String updateBookJson = """
                {"isbn": "9789734612345", "title": "Ion, editia a doua", "publishedYear": 1920, "totalCopies": 3,
                 "authorIds": [%d]}
                """.formatted(rebreanu.getId());
        return switch (write) {
            case CREATE_BOOK -> post("/api/books").contentType(MediaType.APPLICATION_JSON).content(bookJson);
            case UPDATE_BOOK -> put("/api/books/" + ion.getId())
                    .contentType(MediaType.APPLICATION_JSON).content(updateBookJson);
            case DELETE_BOOK -> delete("/api/books/" + ion.getId());
            case CREATE_AUTHOR -> post("/api/authors").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"fullName\": \"Mihail Sadoveanu\"}");
            case UPDATE_AUTHOR -> put("/api/authors/" + slavici.getId())
                    .contentType(MediaType.APPLICATION_JSON).content("{\"fullName\": \"Ioan Slavici Jr\"}");
            case DELETE_AUTHOR -> delete("/api/authors/" + slavici.getId());
        };
    }

    private String databaseState() {
        String books = bookRepository.findAll().stream()
                .map(b -> b.getId() + ":" + b.getIsbn() + ":" + b.getTitle() + ":" + b.getTotalCopies())
                .sorted().collect(Collectors.joining(","));
        String authors = authorRepository.findAll().stream()
                .map(a -> a.getId() + ":" + a.getFullName())
                .sorted().collect(Collectors.joining(","));
        return books + "|" + authors;
    }

    private static String forgedToken(String issuer, List<String> roles) throws Exception {
        RSAKey strangerKey = new RSAKeyGenerator(2048).keyID("stranger").generate();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .subject("sub-forged")
                .claim("email", "forged@library.test")
                .claim("name", "Forged")
                .claim("realm_access", Map.of("roles", roles))
                .expirationTime(new Date(System.currentTimeMillis() + 300_000))
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("stranger").build(), claims);
        jwt.sign(new RSASSASigner(strangerKey));
        return jwt.serialize();
    }
}
