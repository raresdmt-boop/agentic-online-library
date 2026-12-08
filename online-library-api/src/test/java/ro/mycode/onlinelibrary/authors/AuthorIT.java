package ro.mycode.onlinelibrary.authors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.LinkedHashSet;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import ro.mycode.onlinelibrary.TestcontainersConfiguration;
import ro.mycode.onlinelibrary.authors.model.Author;
import ro.mycode.onlinelibrary.authors.repository.AuthorRepository;
import ro.mycode.onlinelibrary.books.BookFixtures;
import ro.mycode.onlinelibrary.books.model.Book;
import ro.mycode.onlinelibrary.books.repository.BookRepository;
import ro.mycode.onlinelibrary.support.FixedClockConfiguration;

@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, FixedClockConfiguration.class})
class AuthorIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuthorRepository authorRepository;

    @Autowired
    private BookRepository bookRepository;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        bookRepository.deleteAll();
        authorRepository.deleteAll();
    }

    @Test
    void createPersistsAuthorAndRejectsTheSameNameInAnotherCase() throws Exception {
        // Act
        String location = mockMvc.perform(post("/api/authors").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\": \"Liviu Rebreanu\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getHeader("Location");

        // Assert
        mockMvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Liviu Rebreanu"));
        mockMvc.perform(post("/api/authors").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\": \"LIVIU REBREANU\"}"))
                .andExpect(status().isConflict());
        assertThat(authorRepository.count()).isEqualTo(1);
    }

    @Test
    void findAllReturnsAuthorsSortedByName() throws Exception {
        // Arrange
        authorRepository.save(AuthorFixtures.rebreanu(null));
        authorRepository.save(AuthorFixtures.slavici(null));

        // Act + Assert
        mockMvc.perform(get("/api/authors"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].fullName").value("Ioan Slavici"))
                .andExpect(jsonPath("$[1].fullName").value("Liviu Rebreanu"));
    }

    @Test
    void updateReturns409WhenNameBelongsToAnotherAuthor() throws Exception {
        // Arrange
        authorRepository.save(AuthorFixtures.rebreanu(null));
        Author slavici = authorRepository.save(AuthorFixtures.slavici(null));

        // Act + Assert
        mockMvc.perform(put("/api/authors/" + slavici.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\": \"Liviu Rebreanu\"}"))
                .andExpect(status().isConflict());
        assertThat(authorRepository.findById(slavici.getId()).orElseThrow().getFullName())
                .isEqualTo("Ioan Slavici");
    }

    @Test
    void deleteReturns409WhileTheAuthorHasBooksAnd204Afterwards() throws Exception {
        // Arrange
        Author rebreanu = authorRepository.save(AuthorFixtures.rebreanu(null));
        Book ion = BookFixtures.ion(null);
        ion.setAuthors(new LinkedHashSet<>(List.of(rebreanu)));
        ion = bookRepository.save(ion);

        // Act + Assert
        mockMvc.perform(delete("/api/authors/" + rebreanu.getId()))
                .andExpect(status().isConflict());
        assertThat(authorRepository.count()).isEqualTo(1);
        mockMvc.perform(delete("/api/books/" + ion.getId()))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/authors/" + rebreanu.getId()))
                .andExpect(status().isNoContent());
        assertThat(authorRepository.count()).isZero();
    }
}
