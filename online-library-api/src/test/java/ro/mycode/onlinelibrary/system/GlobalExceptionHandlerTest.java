package ro.mycode.onlinelibrary.system;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ro.mycode.onlinelibrary.system.exceptions.ConflictException;
import ro.mycode.onlinelibrary.system.exceptions.NotFoundException;

class GlobalExceptionHandlerTest {

    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new Probe())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    private final Logger handlerLogger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private ListAppender<ILoggingEvent> logs;

    @BeforeEach
    void attachLogAppender() {
        logs = new ListAppender<>();
        logs.start();
        handlerLogger.addAppender(logs);
    }

    @AfterEach
    void detachLogAppender() {
        handlerLogger.detachAppender(logs);
    }

    @Test
    void unexpectedExceptionBecomesProblemDetail500WithGenericDetail() throws Exception {
        // Act + Assert
        mockMvc.perform(get("/probe/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.title").value("Internal Server Error"))
                .andExpect(jsonPath("$.detail").value("Unexpected server error"))
                .andExpect(jsonPath("$.instance").value("/probe/boom"));
    }

    @Test
    void unexpectedExceptionMessageDoesNotLeakToTheClient() throws Exception {
        // Act
        String body = mockMvc.perform(get("/probe/boom"))
                .andReturn().getResponse().getContentAsString();

        // Assert
        assertThat(body).doesNotContain("jdbc:mysql://secret-host");
    }

    @Test
    void unexpectedExceptionIsLoggedAtErrorWithTheStackTrace() throws Exception {
        // Act
        mockMvc.perform(get("/probe/boom"));

        // Assert
        assertThat(logs.list).hasSize(1);
        ILoggingEvent event = logs.list.get(0);
        assertThat(event.getLevel()).isEqualTo(Level.ERROR);
        assertThat(event.getFormattedMessage()).isEqualTo("Unhandled exception on GET /probe/boom");
        assertThat(event.getThrowableProxy().getMessage()).contains("jdbc:mysql://secret-host");
    }

    @Test
    void notFoundStaysProblemDetail404AndIsNotLoggedAsError() throws Exception {
        // Act + Assert
        mockMvc.perform(get("/probe/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Thing 7 was not found"));
        assertThat(logs.list).isEmpty();
    }

    @Test
    void conflictStaysProblemDetail409() throws Exception {
        // Act + Assert
        mockMvc.perform(get("/probe/conflict"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Thing is taken"));
    }

    @Test
    void typeMismatchStaysProblemDetail400() throws Exception {
        // Act + Assert
        mockMvc.perform(get("/probe/number/abc"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invalidBodyStaysProblemDetail400WithFieldErrors() throws Exception {
        // Act + Assert
        mockMvc.perform(post("/probe/body").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Request validation failed"))
                .andExpect(jsonPath("$.errors.name").value("must not be blank"));
        assertThat(logs.list).isEmpty();
    }

    @Test
    void unsupportedMethodStays405NotFolded500() throws Exception {
        // Act + Assert
        mockMvc.perform(delete("/probe/boom"))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void accessDeniedIsLeftToSpringSecurity() {
        // Act + Assert
        assertThatThrownBy(() -> mockMvc.perform(get("/probe/denied")))
                .hasRootCauseInstanceOf(AccessDeniedException.class);
        assertThat(logs.list).isEmpty();
    }

    @Test
    void authenticationFailureIsLeftToSpringSecurity() {
        // Act + Assert
        assertThatThrownBy(() -> mockMvc.perform(get("/probe/unauthenticated")))
                .hasRootCauseInstanceOf(BadCredentialsException.class);
        assertThat(logs.list).isEmpty();
    }

    @TestComponent
    @RestController
    @RequestMapping("/probe")
    static class Probe {

        @GetMapping("/boom")
        String boom() {
            throw new IllegalStateException("could not open jdbc:mysql://secret-host/online_library");
        }

        @GetMapping("/missing")
        String missing() {
            throw new MissingThing(7);
        }

        @GetMapping("/conflict")
        String conflict() {
            throw new TakenThing();
        }

        @GetMapping("/number/{id}")
        String number(@PathVariable Long id) {
            return String.valueOf(id);
        }
        @PostMapping("/body")
        String body(@Valid @RequestBody Named named) {
            return named.name();
        }


        @GetMapping("/denied")
        String denied() {
            throw new AccessDeniedException("Access Denied");
        }

        @GetMapping("/unauthenticated")
        String unauthenticated() {
            throw new BadCredentialsException("bad");
        }
    }

    record Named(@NotBlank String name) {
    }

    static class MissingThing extends NotFoundException {

        MissingThing(long id) {
            super("Thing " + id + " was not found");
        }
    }

    static class TakenThing extends ConflictException {

        TakenThing() {
            super("Thing is taken");
        }
    }
}
