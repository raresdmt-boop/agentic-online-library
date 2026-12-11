package ro.mycode.onlinelibrary.books.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import ro.mycode.onlinelibrary.authors.exceptions.AuthorNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ro.mycode.onlinelibrary.books.BookFixtures;
import ro.mycode.onlinelibrary.books.dto.BookRequest;
import ro.mycode.onlinelibrary.books.dto.BookSearchRequest;
import ro.mycode.onlinelibrary.books.exceptions.BookAlreadyExistsException;
import ro.mycode.onlinelibrary.books.exceptions.BookHasLoansException;
import ro.mycode.onlinelibrary.books.exceptions.BookNotFoundException;
import ro.mycode.onlinelibrary.books.exceptions.TotalCopiesBelowBorrowedException;
import ro.mycode.onlinelibrary.books.service.BookCommandService;
import ro.mycode.onlinelibrary.books.service.BookQueryService;
import ro.mycode.onlinelibrary.system.PageResponse;
import ro.mycode.onlinelibrary.support.FixedClockConfiguration;

@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(BookController.class)
@Import(FixedClockConfiguration.class)
class BookControllerTest {

    private static final String ION_JSON = """
            {"isbn": "9789734612345", "title": "Ion", "publishedYear": 1920, "totalCopies": 3, "authorIds": [1]}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BookQueryService bookQueryService;

    @MockitoBean
    private BookCommandService bookCommandService;

    @Test
    void searchUsesDefaultsAndReturnsPage() throws Exception {
        // Arrange
        BookSearchRequest defaults = new BookSearchRequest(null, null, 0, 12, "title", "asc");
        when(bookQueryService.search(defaults))
                .thenReturn(new PageResponse<>(List.of(BookFixtures.ionResponse(1L)), 0, 12, 1, 1));

        // Act + Assert
        mockMvc.perform(get("/api/books"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("Ion"))
                .andExpect(jsonPath("$.content[0].authors[0].fullName").value("Liviu Rebreanu"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(12))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    void searchPassesAllParametersToTheService() throws Exception {
        // Act
        mockMvc.perform(get("/api/books?authorId=7&search=io&page=2&size=50&sort=publishedYear&direction=desc"))
                .andExpect(status().isOk());

        // Assert
        verify(bookQueryService).search(new BookSearchRequest(7L, "io", 2, 50, "publishedYear", "desc"));
    }

    @ParameterizedTest
    @CsvSource({"page, -1", "page, abc", "page, 2147483647", "size, 0", "size, 51", "authorId, abc",
            "sort, isbn", "direction, up"})
    void searchReturns400ForInvalidParameter(String name, String value) throws Exception {
        // Act + Assert
        mockMvc.perform(get("/api/books").param(name, value))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors." + name).exists());
        verifyNoInteractions(bookQueryService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", ", \"authorIds\": []", ", \"authorIds\": [null]", ", \"authorIds\": [1, 1]"})
    void createReturns400WhenAuthorIdsAreInvalid(String authorIdsJson) throws Exception {
        // Arrange
        String json = """
                {"isbn": "9789734612345", "title": "Ion", "publishedYear": 1920, "totalCopies": 3%s}
                """.formatted(authorIdsJson);

        // Act + Assert
        mockMvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(bookCommandService);
    }

    @Test
    void createReturns404WhenAuthorIsMissing() throws Exception {
        // Arrange
        when(bookCommandService.create(any(BookRequest.class))).thenThrow(new AuthorNotFoundException(9L));

        // Act + Assert
        mockMvc.perform(post("/api/books").contentType(MediaType.APPLICATION_JSON).content(ION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Author with id 9 was not found"));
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
                {"isbn": "123", "title": "%s", "publishedYear": 2027, "totalCopies": 0, "authorIds": []}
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

    @Test
    void deleteReturns409WhenBookHasLoans() throws Exception {
        // Arrange
        doThrow(new BookHasLoansException(1L)).when(bookCommandService).delete(1L);

        // Act + Assert
        mockMvc.perform(delete("/api/books/1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Book with id 1 has loans and cannot be deleted"))
                .andExpect(jsonPath("$.instance").value("/api/books/1"));
    }

    @Test
    void updateReturns409WhenTotalCopiesAreBelowTheCopiesNotReturned() throws Exception {
        // Arrange
        when(bookCommandService.update(eq(1L), any(BookRequest.class)))
                .thenThrow(new TotalCopiesBelowBorrowedException(1, 2));

        // Act + Assert
        mockMvc.perform(put("/api/books/1").contentType(MediaType.APPLICATION_JSON).content(ION_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Total copies 1 is below the 2 copies not returned"))
                .andExpect(jsonPath("$.instance").value("/api/books/1"));
    }
}
