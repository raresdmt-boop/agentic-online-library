package ro.mycode.onlinelibrary.loans;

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
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import ro.mycode.onlinelibrary.TestcontainersConfiguration;
import ro.mycode.onlinelibrary.authors.AuthorFixtures;
import ro.mycode.onlinelibrary.authors.model.Author;
import ro.mycode.onlinelibrary.authors.repository.AuthorRepository;
import ro.mycode.onlinelibrary.books.model.Book;
import ro.mycode.onlinelibrary.books.repository.BookRepository;
import ro.mycode.onlinelibrary.loans.repository.LoanRepository;
import ro.mycode.onlinelibrary.support.AuthSupport;
import ro.mycode.onlinelibrary.support.FixedClockConfiguration;
import ro.mycode.onlinelibrary.support.KeycloakTestContainer;
import tools.jackson.databind.ObjectMapper;

/**
 * Access matrix for the F4 routes (contract: openapi.yaml and api-contract.md, "Ruta -> permisiune -> roluri").
 * Every token comes from a real Keycloak login; the only hand-built JWT is the one signed with a foreign key.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, FixedClockConfiguration.class})
class LoanAccessIT {

    private static final AuthSupport AUTH = new AuthSupport();
    private static final long MISSING_ID = 999999L;

    private static String member;
    private static String member2;
    private static String librarian;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private LoanRepository loanRepository;

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private AuthorRepository authorRepository;

    private Book book;
    private Book otherBook;
    private long loanId;

    /** Route, the role the contract allows, and the success status. */
    enum Route {
        BORROW("MEMBER", 201),
        LIST_MINE("MEMBER", 200),
        GET_MINE("MEMBER", 200),
        RENEW("MEMBER", 200),
        ADMIN_LIST("LIBRARIAN", 200),
        ADMIN_RETURN("LIBRARIAN", 200);

        final String allowedRole;
        final int successStatus;

        Route(String allowedRole, int successStatus) {
            this.allowedRole = allowedRole;
            this.successStatus = successStatus;
        }

        boolean memberRoute() {
            return "MEMBER".equals(allowedRole);
        }
    }

    @BeforeAll
    static void loginRealUsers() {
        KeycloakTestContainer.ensureStarted();
        member = AUTH.memberToken();
        member2 = AUTH.member2Token();
        librarian = AUTH.librarianToken();
    }

    @BeforeEach
    void prepareDatabase() throws Exception {
        cleanDatabase();
        Author rebreanu = authorRepository.save(AuthorFixtures.rebreanu(null));
        book = bookRepository.save(Book.builder()
                .isbn("9780000099001")
                .title("Ion")
                .publishedYear(1920)
                .totalCopies(5)
                .createdAt(FixedClockConfiguration.NOW)
                .authors(new LinkedHashSet<>(List.of(rebreanu)))
                .build());
        otherBook = bookRepository.save(Book.builder()
                .isbn("9780000099002")
                .title("Mara")
                .publishedYear(1906)
                .totalCopies(5)
                .createdAt(FixedClockConfiguration.NOW)
                .authors(new LinkedHashSet<>(List.of(rebreanu)))
                .build());
        MvcResult created = mockMvc.perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\": " + book.getId() + "}")
                        .header(HttpHeaders.AUTHORIZATION, AuthSupport.bearer(member)))
                .andExpect(status().isCreated()).andReturn();
        loanId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();
    }

    @AfterEach
    void cleanDatabase() {
        loanRepository.deleteAll();
        bookRepository.deleteAll();
        authorRepository.deleteAll();
    }

    @ParameterizedTest
    @EnumSource(Route.class)
    void withoutTokenReturns401AsProblemJsonAndChangesNothing(Route route) throws Exception {
        // Arrange
        String before = loanState();

        // Act + Assert
        mockMvc.perform(request(route, null))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.detail").exists());
        assertThat(loanState()).isEqualTo(before);
    }

    @ParameterizedTest
    @EnumSource(Route.class)
    void garbageTokenReturns401AndChangesNothing(Route route) throws Exception {
        // Arrange
        String before = loanState();

        // Act + Assert
        mockMvc.perform(request(route, "not-a-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
        assertThat(loanState()).isEqualTo(before);
    }

    @ParameterizedTest
    @EnumSource(Route.class)
    void tokenSignedByAnotherKeyWithTheAllowedRoleReturns401AndChangesNothing(Route route) throws Exception {
        // Arrange
        String before = loanState();
        String forged = forgedToken(KeycloakTestContainer.issuerUri(), List.of(route.allowedRole));

        // Act + Assert
        mockMvc.perform(request(route, forged))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
        assertThat(loanState()).isEqualTo(before);
    }

    @ParameterizedTest
    @EnumSource(Route.class)
    void theRoleWithoutTheAuthorityGets403AsProblemJsonAndChangesNothing(Route route) throws Exception {
        // Arrange
        String before = loanState();
        List<String> wrongCallers = route.memberRoute() ? List.of(librarian) : List.of(member, member2);

        // Act + Assert
        for (String token : wrongCallers) {
            mockMvc.perform(request(route, token))
                    .andExpect(status().isForbidden())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(403))
                    .andExpect(jsonPath("$.title").value("Forbidden"))
                    .andExpect(jsonPath("$.detail").exists());
            assertThat(loanState()).isEqualTo(before);
        }
    }

    @ParameterizedTest
    @EnumSource(Route.class)
    void theAllowedRoleGetsTheContractStatus(Route route) throws Exception {
        // Arrange
        String allowed = route.memberRoute() ? member : librarian;

        // Act + Assert
        mockMvc.perform(request(route, allowed)).andExpect(status().is(route.successStatus));
    }

    @Test
    void successfulWritesChangeTheStoredLoan() throws Exception {
        // Act
        mockMvc.perform(request(Route.RENEW, member)).andExpect(status().isOk());
        mockMvc.perform(request(Route.ADMIN_RETURN, librarian)).andExpect(status().isOk());
        mockMvc.perform(request(Route.BORROW, member2)).andExpect(status().isCreated());

        // Assert
        var renewed = loanRepository.findById(loanId).orElseThrow();
        assertThat(renewed.isRenewed()).isTrue();
        assertThat(renewed.getReturnedAt()).isNotNull();
        assertThat(loanRepository.count()).isEqualTo(2);
    }

    @ParameterizedTest
    @EnumSource(value = Route.class, names = {"BORROW", "GET_MINE", "RENEW", "ADMIN_RETURN"})
    void theWrongRoleOnAMissingResourceStillGets403NotTheResourceError(Route route) throws Exception {
        // Arrange
        String wrong = route.memberRoute() ? librarian : member;

        // Act + Assert
        mockMvc.perform(missingResourceRequest(route, wrong)).andExpect(status().isForbidden());
        mockMvc.perform(missingResourceRequest(route, null)).andExpect(status().isUnauthorized());
        assertThat(loanRepository.count()).isEqualTo(1);
    }

    @ParameterizedTest
    @EnumSource(value = Route.class, names = {"BORROW", "GET_MINE", "RENEW", "ADMIN_RETURN"})
    void theRightRoleOnAMissingResourceGets404(Route route) throws Exception {
        // Arrange
        String allowed = route.memberRoute() ? member : librarian;

        // Act + Assert
        mockMvc.perform(missingResourceRequest(route, allowed))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        assertThat(loanRepository.count()).isEqualTo(1);
    }

    @Test
    void anotherMemberCannotReadOrRenewTheOwnersLoanAndGets404WithoutChanges() throws Exception {
        // Arrange
        String before = loanState();

        // Act + Assert
        mockMvc.perform(request(Route.GET_MINE, member2)).andExpect(status().isNotFound());
        mockMvc.perform(request(Route.RENEW, member2)).andExpect(status().isNotFound());
        assertThat(loanState()).isEqualTo(before);
    }

    @Test
    void theLibrarianIsNotTheOwnerAndCannotUseTheMemberRoutesOnAnyLoan() throws Exception {
        // Arrange
        String before = loanState();

        // Act + Assert
        mockMvc.perform(request(Route.GET_MINE, librarian)).andExpect(status().isForbidden());
        mockMvc.perform(request(Route.RENEW, librarian)).andExpect(status().isForbidden());
        mockMvc.perform(request(Route.LIST_MINE, librarian)).andExpect(status().isForbidden());
        assertThat(loanState()).isEqualTo(before);
    }

    @Test
    void theLibrarianCanReturnALoanOfAnyMember() throws Exception {
        // Arrange
        MvcResult second = mockMvc.perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookId\": " + book.getId() + "}")
                        .header(HttpHeaders.AUTHORIZATION, AuthSupport.bearer(member2)))
                .andExpect(status().isCreated()).andReturn();
        long otherLoan = objectMapper.readTree(second.getResponse().getContentAsString()).get("id").asLong();

        // Act + Assert
        mockMvc.perform(patch("/api/admin/loans/" + otherLoan + "/return")
                        .header(HttpHeaders.AUTHORIZATION, AuthSupport.bearer(librarian)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberEmail").value(AuthSupport.MEMBER2_EMAIL));
        assertThat(loanRepository.findById(otherLoan).orElseThrow().getReturnedAt()).isNotNull();
        assertThat(loanRepository.findById(loanId).orElseThrow().getReturnedAt()).isNull();
    }

    @Test
    void anonymousWithAnInvalidBodyOrParametersGets401NotTheValidationError() throws Exception {
        // Act + Assert
        mockMvc.perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/loans?status=abc&size=0")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/loans/abc")).andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/admin/loans/abc/return")).andExpect(status().isUnauthorized());
        assertThat(loanRepository.count()).isEqualTo(1);
    }

    @Test
    void methodsOutsideTheContractAreNotPublic() throws Exception {
        // Act + Assert
        mockMvc.perform(delete("/api/loans/" + loanId)).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/loans/" + loanId).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/loans/" + loanId)).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/admin/loans/" + loanId + "/return")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/admin/loans")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/loans/" + loanId)).andExpect(status().isUnauthorized());
        assertThat(loanRepository.count()).isEqualTo(1);
    }

    @Test
    void theMemberListShowsOnlyTheCallersLoansForEachMember() throws Exception {
        // Arrange
        mockMvc.perform(request(Route.BORROW, member2)).andExpect(status().isCreated());

        // Act + Assert
        mockMvc.perform(request(Route.LIST_MINE, member))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(loanId))
                .andExpect(jsonPath("$[0].memberEmail").value(AuthSupport.MEMBER_EMAIL));
        mockMvc.perform(request(Route.LIST_MINE, member2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].memberEmail").value(AuthSupport.MEMBER2_EMAIL));
        mockMvc.perform(request(Route.ADMIN_LIST, librarian))
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    private MockHttpServletRequestBuilder request(Route route, String token) {
        MockHttpServletRequestBuilder request = switch (route) {
            case BORROW -> post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"bookId\": " + otherBook.getId() + "}");
            case LIST_MINE -> get("/api/loans");
            case GET_MINE -> get("/api/loans/" + loanId);
            case RENEW -> patch("/api/loans/" + loanId + "/renew");
            case ADMIN_LIST -> get("/api/admin/loans");
            case ADMIN_RETURN -> patch("/api/admin/loans/" + loanId + "/return");
        };
        return withToken(request, token);
    }

    private MockHttpServletRequestBuilder missingResourceRequest(Route route, String token) {
        MockHttpServletRequestBuilder request = switch (route) {
            case BORROW -> post("/api/loans").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"bookId\": " + MISSING_ID + "}");
            case GET_MINE -> get("/api/loans/" + MISSING_ID);
            case RENEW -> patch("/api/loans/" + MISSING_ID + "/renew");
            case ADMIN_RETURN -> patch("/api/admin/loans/" + MISSING_ID + "/return");
            default -> throw new IllegalArgumentException(route.name());
        };
        return withToken(request, token);
    }

    private MockHttpServletRequestBuilder withToken(MockHttpServletRequestBuilder request, String token) {
        return token == null ? request : request.header(HttpHeaders.AUTHORIZATION, AuthSupport.bearer(token));
    }

    private String loanState() {
        return loanRepository.findAll().stream()
                .map(l -> l.getId() + ":" + l.getMemberId() + ":" + l.getDueDate() + ":" + l.getReturnedAt()
                        + ":" + l.isRenewed() + ":" + l.getFine())
                .sorted().collect(Collectors.joining(","));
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
