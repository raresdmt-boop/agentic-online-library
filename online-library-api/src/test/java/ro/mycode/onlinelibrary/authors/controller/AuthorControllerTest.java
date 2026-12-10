package ro.mycode.onlinelibrary.authors.controller;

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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ro.mycode.onlinelibrary.authors.AuthorFixtures;
import ro.mycode.onlinelibrary.authors.dto.AuthorRequest;
import ro.mycode.onlinelibrary.authors.exceptions.AuthorAlreadyExistsException;
import ro.mycode.onlinelibrary.authors.exceptions.AuthorInUseException;
import ro.mycode.onlinelibrary.authors.exceptions.AuthorNotFoundException;
import ro.mycode.onlinelibrary.authors.service.AuthorCommandService;
import ro.mycode.onlinelibrary.authors.service.AuthorQueryService;
import ro.mycode.onlinelibrary.support.FixedClockConfiguration;

@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(AuthorController.class)
@Import(FixedClockConfiguration.class)
class AuthorControllerTest {

    private static final String REBREANU_JSON = """
            {"fullName": "Liviu Rebreanu"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthorQueryService authorQueryService;

    @MockitoBean
    private AuthorCommandService authorCommandService;

    @Test
    void findAllReturns200WithAuthors() throws Exception {
        // Arrange
        when(authorQueryService.findAll()).thenReturn(List.of(AuthorFixtures.rebreanuResponse(1L)));

        // Act + Assert
        mockMvc.perform(get("/api/authors"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].fullName").value("Liviu Rebreanu"));
    }

    @Test
    void findByIdReturns200WhenAuthorExists() throws Exception {
        // Arrange
        when(authorQueryService.findById(1L)).thenReturn(AuthorFixtures.rebreanuResponse(1L));

        // Act + Assert
        mockMvc.perform(get("/api/authors/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    void findByIdReturns404WhenAuthorIsMissing() throws Exception {
        // Arrange
        when(authorQueryService.findById(99L)).thenThrow(new AuthorNotFoundException(99L));

        // Act + Assert
        mockMvc.perform(get("/api/authors/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Author with id 99 was not found"));
    }

    @Test
    void findByIdReturns400WhenIdIsNotANumber() throws Exception {
        // Act + Assert
        mockMvc.perform(get("/api/authors/abc"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(authorQueryService);
    }

    @Test
    void createReturns201WithLocation() throws Exception {
        // Arrange
        when(authorCommandService.create(any(AuthorRequest.class)))
                .thenReturn(AuthorFixtures.rebreanuResponse(1L));

        // Act + Assert
        mockMvc.perform(post("/api/authors").contentType(MediaType.APPLICATION_JSON).content(REBREANU_JSON))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/authors/1"))
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    void createReturns409WhenNameIsTaken() throws Exception {
        // Arrange
        when(authorCommandService.create(any(AuthorRequest.class)))
                .thenThrow(new AuthorAlreadyExistsException(AuthorFixtures.REBREANU));

        // Act + Assert
        mockMvc.perform(post("/api/authors").contentType(MediaType.APPLICATION_JSON).content(REBREANU_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Author with name 'Liviu Rebreanu' already exists"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"fullName\": \"  \"}"})
    void createReturns400WhenNameIsMissingOrBlank(String json) throws Exception {
        // Act + Assert
        mockMvc.perform(post("/api/authors").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.fullName").exists());
        verifyNoInteractions(authorCommandService);
    }

    @Test
    void createReturns400WhenNameIsTooLong() throws Exception {
        // Act + Assert
        mockMvc.perform(post("/api/authors").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\": \"%s\"}".formatted("a".repeat(121))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.fullName").exists());
        verifyNoInteractions(authorCommandService);
    }

    @Test
    void updateReturns200WithUpdatedAuthor() throws Exception {
        // Arrange
        when(authorCommandService.update(eq(1L), any(AuthorRequest.class)))
                .thenReturn(AuthorFixtures.rebreanuResponse(1L));

        // Act + Assert
        mockMvc.perform(put("/api/authors/1").contentType(MediaType.APPLICATION_JSON).content(REBREANU_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Liviu Rebreanu"));
    }

    @Test
    void deleteReturns204() throws Exception {
        // Act + Assert
        mockMvc.perform(delete("/api/authors/1"))
                .andExpect(status().isNoContent());
    }

    @Test
    void deleteReturns409WhenAuthorHasBooks() throws Exception {
        // Arrange
        doThrow(new AuthorInUseException(1L)).when(authorCommandService).delete(1L);

        // Act + Assert
        mockMvc.perform(delete("/api/authors/1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Author with id 1 still has books"));
    }
}
