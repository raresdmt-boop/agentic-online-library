package ro.mycode.onlinelibrary.books;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import ro.mycode.onlinelibrary.TestcontainersConfiguration;
import ro.mycode.onlinelibrary.books.model.Book;
import ro.mycode.onlinelibrary.books.repository.BookRepository;
import ro.mycode.onlinelibrary.support.FixedClockConfiguration;

@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, FixedClockConfiguration.class})
class BookIT {

    private static final String ION_JSON = """
            {"isbn": "9789734612345", "title": "Ion", "publishedYear": 1920, "totalCopies": 3}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BookRepository bookRepository;

    @BeforeEach
    void cleanDatabase() {
        bookRepository.deleteAll();
    }

    @Test
    void createPersistsBookAndLocationLeadsToIt() throws Exception {
        // Act
        String location = mockMvc.perform(post("/api/books")
                        .contentType(MediaType.APPLICATION_JSON).content(ION_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.availableCopies").value(3))
                .andReturn().getResponse().getHeader("Location");

        // Assert
        mockMvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isbn").value(BookFixtures.ION_ISBN))
                .andExpect(jsonPath("$.createdAt").value("2026-01-15T10:00:00Z"));
        Book saved = bookRepository.findAll().getFirst();
        assertThat(saved.getPublishedYear()).isEqualTo(1920);
        assertThat(saved.getCreatedAt()).isEqualTo(FixedClockConfiguration.NOW);
    }

    @Test
    void createReturns409WhenIsbnAlreadyExists() throws Exception {
        // Arrange
        bookRepository.save(BookFixtures.ion(null));

        // Act + Assert
        mockMvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON).content(ION_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Book with ISBN '9789734612345' already exists"));
        assertThat(bookRepository.count()).isEqualTo(1);
    }

    @Test
    void createAllowsSameTitleWithAnotherIsbn() throws Exception {
        // Arrange
        bookRepository.save(BookFixtures.ion(null));
        String sameTitleJson = """
                {"isbn": "9789734698765", "title": "Ion", "publishedYear": 2000, "totalCopies": 1}
                """;

        // Act + Assert
        mockMvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON).content(sameTitleJson))
                .andExpect(status().isCreated());
        assertThat(bookRepository.count()).isEqualTo(2);
    }

    @Test
    void createReturns400WhenPublishedYearIsAfterTheClockYear() throws Exception {
        // Arrange
        String futureJson = """
                {"isbn": "9789734612345", "title": "Ion", "publishedYear": 2027, "totalCopies": 3}
                """;

        // Act + Assert
        mockMvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON).content(futureJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.publishedYear").exists());
        assertThat(bookRepository.count()).isZero();
    }

    @Test
    void findAllReturnsBooksSortedByTitle() throws Exception {
        // Arrange
        bookRepository.save(BookFixtures.mara(null));
        bookRepository.save(BookFixtures.ion(null));

        // Act + Assert
        mockMvc.perform(get("/api/books"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Ion"))
                .andExpect(jsonPath("$[1].title").value("Mara"));
    }

    @Test
    void updateChangesStoredBook() throws Exception {
        // Arrange
        Book ion = bookRepository.save(BookFixtures.ion(null));
        String updateJson = """
                {"isbn": "9789734612345", "title": "Ion, vol. 1", "publishedYear": 1921, "totalCopies": 7}
                """;

        // Act
        mockMvc.perform(put("/api/books/" + ion.getId())
                        .contentType(MediaType.APPLICATION_JSON).content(updateJson))
                .andExpect(status().isOk());

        // Assert
        Book updated = bookRepository.findById(ion.getId()).orElseThrow();
        assertThat(updated.getTitle()).isEqualTo("Ion, vol. 1");
        assertThat(updated.getPublishedYear()).isEqualTo(1921);
        assertThat(updated.getTotalCopies()).isEqualTo(7);
        assertThat(updated.getCreatedAt()).isEqualTo(FixedClockConfiguration.NOW);
    }

    @Test
    void updateReturns409WhenIsbnBelongsToAnotherBook() throws Exception {
        // Arrange
        bookRepository.save(BookFixtures.ion(null));
        Book mara = bookRepository.save(BookFixtures.mara(null));

        // Act + Assert
        mockMvc.perform(put("/api/books/" + mara.getId())
                        .contentType(MediaType.APPLICATION_JSON).content(ION_JSON))
                .andExpect(status().isConflict());
        assertThat(bookRepository.findById(mara.getId()).orElseThrow().getIsbn())
                .isEqualTo(BookFixtures.MARA_ISBN);
    }

    @Test
    void deleteRemovesBookAndSecondDeleteReturns404() throws Exception {
        // Arrange
        Book ion = bookRepository.save(BookFixtures.ion(null));

        // Act + Assert
        mockMvc.perform(delete("/api/books/" + ion.getId()))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/books/" + ion.getId()))
                .andExpect(status().isNotFound());
        assertThat(bookRepository.count()).isZero();
    }
}
