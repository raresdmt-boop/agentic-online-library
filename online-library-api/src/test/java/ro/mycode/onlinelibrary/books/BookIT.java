package ro.mycode.onlinelibrary.books;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import ro.mycode.onlinelibrary.TestcontainersConfiguration;
import ro.mycode.onlinelibrary.authors.AuthorFixtures;
import ro.mycode.onlinelibrary.authors.model.Author;
import ro.mycode.onlinelibrary.authors.repository.AuthorRepository;
import ro.mycode.onlinelibrary.books.model.Book;
import ro.mycode.onlinelibrary.books.repository.BookRepository;
import ro.mycode.onlinelibrary.loans.model.Loan;
import ro.mycode.onlinelibrary.loans.repository.LoanRepository;
import ro.mycode.onlinelibrary.support.FixedClockConfiguration;
import ro.mycode.onlinelibrary.support.AuthSupport;

@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, FixedClockConfiguration.class})
class BookIT {

    private static final String ION_JSON = """
            {"isbn": "9789734612345", "title": "Ion", "publishedYear": 1920, "totalCopies": 3, "authorIds": [%d]}
            """;

    private static String librarianAuth;

    @BeforeAll
    static void loginAsLibrarian() {
        librarianAuth = AuthSupport.bearer(new AuthSupport().librarianToken());
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private AuthorRepository authorRepository;

    @Autowired
    private LoanRepository loanRepository;

    private Author rebreanu;
    private Author slavici;

    @BeforeEach
    void prepareDatabase() {
        cleanDatabase();
        rebreanu = authorRepository.save(AuthorFixtures.rebreanu(null));
        slavici = authorRepository.save(AuthorFixtures.slavici(null));
    }

    @AfterEach
    void cleanDatabase() {
        loanRepository.deleteAll();
        bookRepository.deleteAll();
        authorRepository.deleteAll();
    }

    @Test
    void createPersistsBookAndLocationLeadsToIt() throws Exception {
        // Act
        String location = mockMvc.perform(post("/api/books").header("Authorization", librarianAuth)
                        .contentType(MediaType.APPLICATION_JSON).content(ionJson()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.availableCopies").value(3))
                .andExpect(jsonPath("$.authors[0].fullName").value("Liviu Rebreanu"))
                .andReturn().getResponse().getHeader("Location");

        // Assert
        mockMvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isbn").value(BookFixtures.ION_ISBN))
                .andExpect(jsonPath("$.createdAt").value("2026-01-15T10:00:00Z"))
                .andExpect(jsonPath("$.authors.length()").value(1))
                .andExpect(jsonPath("$.authors[0].id").value(rebreanu.getId()));
        Book saved = bookRepository.findAll().getFirst();
        assertThat(saved.getPublishedYear()).isEqualTo(1920);
        assertThat(saved.getCreatedAt()).isEqualTo(FixedClockConfiguration.NOW);
    }

    @Test
    void createReturns409WhenIsbnAlreadyExists() throws Exception {
        // Arrange
        bookRepository.save(ion());

        // Act + Assert
        mockMvc.perform(post("/api/books").header("Authorization", librarianAuth).contentType(MediaType.APPLICATION_JSON).content(ionJson()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Book with ISBN '9789734612345' already exists"));
        assertThat(bookRepository.count()).isEqualTo(1);
    }

    @Test
    void createAllowsSameTitleWithAnotherIsbn() throws Exception {
        // Arrange
        bookRepository.save(ion());
        String sameTitleJson = """
                {"isbn": "9789734698765", "title": "Ion", "publishedYear": 2000, "totalCopies": 1, "authorIds": [%d]}
                """.formatted(rebreanu.getId());

        // Act + Assert
        mockMvc.perform(post("/api/books").header("Authorization", librarianAuth).contentType(MediaType.APPLICATION_JSON).content(sameTitleJson))
                .andExpect(status().isCreated());
        assertThat(bookRepository.count()).isEqualTo(2);
    }

    @Test
    void createReturns400WhenPublishedYearIsAfterTheClockYear() throws Exception {
        // Arrange
        String futureJson = """
                {"isbn": "9789734612345", "title": "Ion", "publishedYear": 2027, "totalCopies": 3, "authorIds": [%d]}
                """.formatted(rebreanu.getId());

        // Act + Assert
        mockMvc.perform(post("/api/books").header("Authorization", librarianAuth).contentType(MediaType.APPLICATION_JSON).content(futureJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.publishedYear").exists());
        assertThat(bookRepository.count()).isZero();
    }

    @Test
    void createReturns404AndSavesNothingWhenAnAuthorIsMissing() throws Exception {
        // Arrange
        String json = """
                {"isbn": "9789734612345", "title": "Ion", "publishedYear": 1920, "totalCopies": 3,
                 "authorIds": [%d, 999999]}
                """.formatted(rebreanu.getId());

        // Act + Assert
        mockMvc.perform(post("/api/books").header("Authorization", librarianAuth).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Author with id 999999 was not found"));
        assertThat(bookRepository.count()).isZero();
    }

    @Test
    void searchReturnsBooksSortedByTitleWithTheirAuthors() throws Exception {
        // Arrange
        bookRepository.save(mara());
        saveBook("9789730000001", "Ion", 1920, rebreanu, slavici);

        // Act + Assert
        mockMvc.perform(get("/api/books"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("Ion"))
                .andExpect(jsonPath("$.content[0].authors[0].fullName").value("Ioan Slavici"))
                .andExpect(jsonPath("$.content[0].authors[1].fullName").value("Liviu Rebreanu"))
                .andExpect(jsonPath("$.content[1].title").value("Mara"))
                .andExpect(jsonPath("$.size").value(12))
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void searchCountsABookWithTwoAuthorsOnce() throws Exception {
        // Arrange
        saveBook("9789730000001", "Ion", 1920, rebreanu, slavici);
        saveBook("9789730000002", "Mara", 1906, slavici);

        // Act + Assert
        mockMvc.perform(get("/api/books"))
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.totalElements").value(2));
        mockMvc.perform(get("/api/books?size=1&authorId=" + rebreanu.getId()))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].authors.length()").value(2))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    void searchCombinesAuthorAndTitleFiltersIgnoringCase() throws Exception {
        // Arrange
        saveBook("9789730000001", "Padurea spanzuratilor", 1922, rebreanu);
        saveBook("9789730000002", "Padurea nebuna", 1963, slavici);
        saveBook("9789730000003", "Ion", 1920, rebreanu);

        // Act + Assert
        mockMvc.perform(get("/api/books?search=PADUREA&authorId=" + rebreanu.getId()))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Padurea spanzuratilor"));
    }

    @Test
    void searchTreatsLikeWildcardsAsPlainText() throws Exception {
        // Arrange
        saveBook("9789730000001", "100% Java", 2020, rebreanu);
        saveBook("9789730000002", "snake_case", 2020, rebreanu);
        saveBook("9789730000003", "Ion", 1920, rebreanu);

        // Act + Assert
        mockMvc.perform(get("/api/books").param("search", "%"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("100% Java"));
        mockMvc.perform(get("/api/books").param("search", "_"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("snake_case"));
    }

    @Test
    void searchSortsDescendingAndPaginates() throws Exception {
        // Arrange
        saveBook("9789730000001", "Ion", 1920, rebreanu);
        saveBook("9789730000002", "Mara", 1906, slavici);
        saveBook("9789730000003", "Baltagul", 1930, slavici);

        // Act + Assert
        mockMvc.perform(get("/api/books?sort=publishedYear&direction=desc&size=2&page=1"))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Mara"))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    void searchReturnsEmptyPageForUnknownAuthorAndForTheLastAllowedPage() throws Exception {
        // Arrange
        bookRepository.save(ion());

        // Act + Assert
        mockMvc.perform(get("/api/books?authorId=999999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/books?size=50&page=" + Integer.MAX_VALUE / 50))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));
    }

    @Test
    void updateChangesStoredBookAndReplacesItsAuthors() throws Exception {
        // Arrange
        Book ion = bookRepository.save(ion());
        String updateJson = """
                {"isbn": "9789734612345", "title": "Ion, vol. 1", "publishedYear": 1921, "totalCopies": 7,
                 "authorIds": [%d]}
                """.formatted(slavici.getId());

        // Act
        mockMvc.perform(put("/api/books/" + ion.getId()).header("Authorization", librarianAuth)
                        .contentType(MediaType.APPLICATION_JSON).content(updateJson))
                .andExpect(status().isOk());

        // Assert
        Book updated = bookRepository.findById(ion.getId()).orElseThrow();
        assertThat(updated.getTitle()).isEqualTo("Ion, vol. 1");
        assertThat(updated.getPublishedYear()).isEqualTo(1921);
        assertThat(updated.getTotalCopies()).isEqualTo(7);
        assertThat(updated.getCreatedAt()).isEqualTo(FixedClockConfiguration.NOW);
        mockMvc.perform(get("/api/books/" + ion.getId()))
                .andExpect(jsonPath("$.authors.length()").value(1))
                .andExpect(jsonPath("$.authors[0].fullName").value("Ioan Slavici"));
    }

    @Test
    void updateReturns409WhenIsbnBelongsToAnotherBook() throws Exception {
        // Arrange
        bookRepository.save(ion());
        Book mara = bookRepository.save(mara());

        // Act + Assert
        mockMvc.perform(put("/api/books/" + mara.getId()).header("Authorization", librarianAuth)
                        .contentType(MediaType.APPLICATION_JSON).content(ionJson()))
                .andExpect(status().isConflict());
        assertThat(bookRepository.findById(mara.getId()).orElseThrow().getIsbn())
                .isEqualTo(BookFixtures.MARA_ISBN);
    }

    @Test
    void deleteRemovesBookAndSecondDeleteReturns404() throws Exception {
        // Arrange
        Book ion = bookRepository.save(ion());

        // Act + Assert
        mockMvc.perform(delete("/api/books/" + ion.getId()).header("Authorization", librarianAuth))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/books/" + ion.getId()).header("Authorization", librarianAuth))
                .andExpect(status().isNotFound());
        assertThat(bookRepository.count()).isZero();
        assertThat(authorRepository.count()).isEqualTo(2);
    }

    private String ionJson() {
        return ION_JSON.formatted(rebreanu.getId());
    }

    private Book ion() {
        return withAuthors(BookFixtures.ion(null), rebreanu);
    }

    private Book mara() {
        return withAuthors(BookFixtures.mara(null), slavici);
    }

    private void saveBook(String isbn, String title, int publishedYear, Author... authors) {
        Book book = BookFixtures.ion(null);
        book.setIsbn(isbn);
        book.setTitle(title);
        book.setPublishedYear(publishedYear);
        bookRepository.save(withAuthors(book, authors));
    }

    private Book withAuthors(Book book, Author... authors) {
        book.setAuthors(new LinkedHashSet<>(List.of(authors)));
        return book;
    }

    @Test
    void availableCopiesAreTotalMinusLoansNotReturnedOnGetAndOnSearch() throws Exception {
        // Arrange
        Book ion = bookRepository.save(ion());
        saveLoan(ion, null);
        saveLoan(ion, null);
        saveLoan(ion, LocalDate.of(2026, 1, 10));

        // Act + Assert
        mockMvc.perform(get("/api/books/" + ion.getId()))
                .andExpect(jsonPath("$.totalCopies").value(3))
                .andExpect(jsonPath("$.availableCopies").value(1));
        mockMvc.perform(get("/api/books"))
                .andExpect(jsonPath("$.content[0].availableCopies").value(1));
    }

    @Test
    void deleteReturns409AndKeepsTheBookWhenItHasLoansEvenReturnedOnes() throws Exception {
        // Arrange
        Book ion = bookRepository.save(ion());
        saveLoan(ion, LocalDate.of(2026, 1, 10));

        // Act + Assert
        mockMvc.perform(delete("/api/books/" + ion.getId()).header("Authorization", librarianAuth))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Book with id " + ion.getId() + " has loans and cannot be deleted"));
        assertThat(bookRepository.existsById(ion.getId())).isTrue();
    }

    @Test
    void updateReturns409BelowTheCopiesNotReturnedAndAcceptsEqualToThem() throws Exception {
        // Arrange
        Book ion = bookRepository.save(ion());
        saveLoan(ion, null);
        saveLoan(ion, null);
        String below = ionUpdateJson(1);
        String equal = ionUpdateJson(2);

        // Act + Assert
        mockMvc.perform(put("/api/books/" + ion.getId()).header("Authorization", librarianAuth)
                        .contentType(MediaType.APPLICATION_JSON).content(below))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Total copies 1 is below the 2 copies not returned"));
        assertThat(bookRepository.findById(ion.getId()).orElseThrow().getTotalCopies()).isEqualTo(3);
        mockMvc.perform(put("/api/books/" + ion.getId()).header("Authorization", librarianAuth)
                        .contentType(MediaType.APPLICATION_JSON).content(equal))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCopies").value(2))
                .andExpect(jsonPath("$.availableCopies").value(0));
    }

    private String ionUpdateJson(int totalCopies) {
        return """
                {"isbn": "9789734612345", "title": "Ion", "publishedYear": 1920, "totalCopies": %d, "authorIds": [%d]}
                """.formatted(totalCopies, rebreanu.getId());
    }

    private void saveLoan(Book book, LocalDate returnedAt) {
        loanRepository.save(Loan.builder()
                .memberId("member-sub").memberEmail("member@library.test").memberName("Member")
                .book(book).borrowedAt(LocalDate.of(2026, 1, 1)).dueDate(LocalDate.of(2026, 1, 15))
                .returnedAt(returnedAt).fine(BigDecimal.ZERO.setScale(2)).build());
    }
}
