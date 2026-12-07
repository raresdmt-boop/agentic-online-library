package ro.mycode.onlinelibrary.books.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ro.mycode.onlinelibrary.books.BookFixtures;
import ro.mycode.onlinelibrary.books.dto.BookRequest;
import ro.mycode.onlinelibrary.books.exceptions.BookAlreadyExistsException;
import ro.mycode.onlinelibrary.books.exceptions.BookNotFoundException;
import ro.mycode.onlinelibrary.books.service.BookCommandService;
import ro.mycode.onlinelibrary.books.service.BookQueryService;
import ro.mycode.onlinelibrary.support.FixedClockConfiguration;

@WebMvcTest(BookController.class)
@Import(FixedClockConfiguration.class)
class BookControllerTest {

    private static final String ION_JSON = """
            {"isbn": "9789734612345", "title": "Ion", "publishedYear": 1920, "totalCopies": 3}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BookQueryService bookQueryService;

    @MockitoBean
    private BookCommandService bookCommandService;

    @Test
    void findAllReturns200WithBooks() throws Exception {
        // Arrange
        when(bookQueryService.findAll()).thenReturn(List.of(BookFixtures.ionResponse(1L)));

        // Act + Assert
        mockMvc.perform(get("/api/books"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].title").value("Ion"));
    }

    @Test
    void findByIdReturns200WhenBookExists() throws Exception {
        // Arrange
        when(bookQueryService.findById(1L)).thenReturn(BookFixtures.ionResponse(1L));

        // Act + Assert
        mockMvc.perform(get("/api/books/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.availableCopies").value(3))
                .andExpect(jsonPath("$.createdAt").value("2026-01-15T10:00:00Z"));
    }

    @Test
    void findByIdReturns404WhenBookIsMissing() throws Exception {
        // Arrange
        when(bookQueryService.findById(99L)).thenThrow(new BookNotFoundException(99L));

        // Act + Assert
        mockMvc.perform(get("/api/books/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Book with id 99 was not found"));
    }

    @Test
    void createReturns201WithLocation() throws Exception {
        // Arrange
        when(bookCommandService.create(any(BookRequest.class))).thenReturn(BookFixtures.ionResponse(1L));

        // Act + Assert
        mockMvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON).content(ION_JSON))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/books/1"))
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    void createReturns409WhenIsbnIsTaken() throws Exception {
        // Arrange
        when(bookCommandService.create(any(BookRequest.class)))
                .thenThrow(new BookAlreadyExistsException(BookFixtures.ION_ISBN));

        // Act + Assert
        mockMvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON).content(ION_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Book with ISBN '9789734612345' already exists"));
    }

    @Test
    void createReturns400WithFieldErrorsWhenRequestIsInvalid() throws Exception {
        // Arrange
        String invalidJson = """
                {"isbn": "123", "title": "%s", "publishedYear": 2027, "totalCopies": 0}
                """.formatted("a".repeat(201));

        // Act + Assert
        mockMvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON).content(invalidJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Request validation failed"))
                .andExpect(jsonPath("$.errors.isbn").value("must have exactly 13 digits"))
                .andExpect(jsonPath("$.errors.title").exists())
                .andExpect(jsonPath("$.errors.publishedYear").value("must be between 1450 and the current year"))
                .andExpect(jsonPath("$.errors.totalCopies").exists());
        verifyNoInteractions(bookCommandService);
    }

    @Test
    void createReturns400WhenFieldsAreMissing() throws Exception {
        // Act + Assert
        mockMvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.isbn").exists())
                .andExpect(jsonPath("$.errors.title").exists())
                .andExpect(jsonPath("$.errors.publishedYear").exists())
                .andExpect(jsonPath("$.errors.totalCopies").exists());
    }

    @Test
    void updateReturns200WithUpdatedBook() throws Exception {
        // Arrange
        when(bookCommandService.update(eq(1L), any(BookRequest.class))).thenReturn(BookFixtures.ionResponse(1L));

        // Act + Assert
        mockMvc.perform(put("/api/books/1").contentType(MediaType.APPLICATION_JSON).content(ION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Ion"));
    }

    @Test
    void deleteReturns204WhenBookExists() throws Exception {
        // Act + Assert
        mockMvc.perform(delete("/api/books/1"))
                .andExpect(status().isNoContent());
    }

    @Test
    void deleteReturns404WhenBookIsMissing() throws Exception {
        // Arrange
        doThrow(new BookNotFoundException(99L)).when(bookCommandService).delete(99L);

        // Act + Assert
        mockMvc.perform(delete("/api/books/99"))
                .andExpect(status().isNotFound());
    }
}
