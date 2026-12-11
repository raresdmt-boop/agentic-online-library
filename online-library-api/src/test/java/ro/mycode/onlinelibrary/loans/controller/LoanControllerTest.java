package ro.mycode.onlinelibrary.loans.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import ro.mycode.onlinelibrary.books.exceptions.BookNotFoundException;
import ro.mycode.onlinelibrary.loans.LoanFixtures;
import ro.mycode.onlinelibrary.loans.exceptions.BookAlreadyBorrowedException;
import ro.mycode.onlinelibrary.loans.exceptions.BookNotAvailableException;
import ro.mycode.onlinelibrary.loans.exceptions.LoanAlreadyRenewedException;
import ro.mycode.onlinelibrary.loans.exceptions.LoanAlreadyReturnedException;
import ro.mycode.onlinelibrary.loans.exceptions.LoanNotFoundException;
import ro.mycode.onlinelibrary.loans.exceptions.LoanOverdueException;
import ro.mycode.onlinelibrary.loans.exceptions.LoanLimitReachedException;
import ro.mycode.onlinelibrary.loans.exceptions.MemberHasOverdueLoanException;
import ro.mycode.onlinelibrary.loans.service.LoanCommandService;
import ro.mycode.onlinelibrary.loans.service.LoanQueryService;

@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(LoanController.class)
class LoanControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private LoanCommandService loanCommandService;

    @MockitoBean
    private LoanQueryService loanQueryService;

    private MockHttpServletRequestBuilder borrow(String json) {
        return post("/api/loans").principal(LoanFixtures.memberAuthentication())
                .contentType(MediaType.APPLICATION_JSON).content(json);
    }

    @Test
    void borrowReturns201WithLocationAndTheLoan() throws Exception {
        // Arrange
        when(loanCommandService.borrow(LoanFixtures.member(), 1L)).thenReturn(LoanFixtures.activeResponse(7L, 1L));

        // Act + Assert
        mockMvc.perform(borrow("{\"bookId\": 1}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/loans/7"))
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.borrowedAt").value("2026-01-15"))
                .andExpect(jsonPath("$.dueDate").value("2026-01-29"))
                .andExpect(jsonPath("$.returnedAt").doesNotExist())
                .andExpect(jsonPath("$.renewed").value(false))
                .andExpect(jsonPath("$.daysLate").value(0))
                .andExpect(jsonPath("$.fine").value(0.00))
                .andExpect(jsonPath("$.memberEmail").value("member@library.test"))
                .andExpect(jsonPath("$.bookId").value(1))
                .andExpect(jsonPath("$.bookTitle").value("Ion"));
        verify(loanCommandService).borrow(LoanFixtures.member(), 1L);
    }

    @Test
    void borrowReturns404WhenTheBookIsMissing() throws Exception {
        // Arrange
        when(loanCommandService.borrow(LoanFixtures.member(), 999999L)).thenThrow(new BookNotFoundException(999999L));

        // Act + Assert
        mockMvc.perform(borrow("{\"bookId\": 999999}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Book with id 999999 was not found"))
                .andExpect(jsonPath("$.instance").value("/api/loans"));
    }

    static Stream<Arguments> conflicts() {
        return Stream.of(
                Arguments.of(new BookNotAvailableException("Ion"), "Book 'Ion' has no copy available"),
                Arguments.of(new LoanLimitReachedException(3), "You already have 3 loans not returned"),
                Arguments.of(new MemberHasOverdueLoanException(),
                        "You have an overdue loan and cannot borrow another book"),
                Arguments.of(new BookAlreadyBorrowedException("Ion"),
                        "You have already borrowed the book 'Ion' and have not returned it"));
    }

    @ParameterizedTest
    @MethodSource("conflicts")
    void borrowReturns409WithTheRuleMessage(RuntimeException exception, String message) throws Exception {
        // Arrange
        when(loanCommandService.borrow(LoanFixtures.member(), 1L)).thenThrow(exception);

        // Act + Assert
        mockMvc.perform(borrow("{\"bookId\": 1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(message))
                .andExpect(jsonPath("$.instance").value("/api/loans"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"bookId\": null}", "{\"other\": 1}"})
    void borrowReturns400WhenBookIdIsMissing(String json) throws Exception {
        // Act + Assert
        mockMvc.perform(borrow(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.bookId").value("must not be null"));
        verifyNoInteractions(loanCommandService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "not json", "{\"bookId\": \"abc\"}", "[1]"})
    void borrowReturns400WhenTheBodyIsUnreadable(String json) throws Exception {
        // Act + Assert
        mockMvc.perform(borrow(json))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(loanCommandService);
    }

    @Test
    void listMineReturns200WithTheLoansOfTheTokenMember() throws Exception {
        // Arrange
        when(loanQueryService.listMine(LoanFixtures.member()))
                .thenReturn(List.of(LoanFixtures.activeResponse(7L, 1L), LoanFixtures.activeResponse(6L, 2L)));

        // Act + Assert
        mockMvc.perform(get("/api/loans").principal(LoanFixtures.memberAuthentication()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(7))
                .andExpect(jsonPath("$[1].id").value(6))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$[0].memberEmail").value("member@library.test"));
        verify(loanQueryService).listMine(LoanFixtures.member());
    }

    @Test
    void listMineReturns200WithAnEmptyArrayWhenThereAreNoLoans() throws Exception {
        // Arrange
        when(loanQueryService.listMine(LoanFixtures.member())).thenReturn(List.of());

        // Act + Assert
        mockMvc.perform(get("/api/loans").principal(LoanFixtures.memberAuthentication()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void getMineReturns200WithTheLoan() throws Exception {
        // Arrange
        when(loanQueryService.getMine(LoanFixtures.member(), 7L)).thenReturn(LoanFixtures.activeResponse(7L, 1L));

        // Act + Assert
        mockMvc.perform(get("/api/loans/7").principal(LoanFixtures.memberAuthentication()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.dueDate").value("2026-01-29"))
                .andExpect(jsonPath("$.bookTitle").value("Ion"));
    }

    @Test
    void getMineReturns404WhenTheLoanIsMissingOrNotMine() throws Exception {
        // Arrange
        when(loanQueryService.getMine(LoanFixtures.member(), 99L)).thenThrow(new LoanNotFoundException(99L));

        // Act + Assert
        mockMvc.perform(get("/api/loans/99").principal(LoanFixtures.memberAuthentication()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Loan with id 99 was not found"))
                .andExpect(jsonPath("$.instance").value("/api/loans/99"));
    }

    @Test
    void getMineReturns400WhenTheIdIsNotANumber() throws Exception {
        // Act + Assert
        mockMvc.perform(get("/api/loans/abc").principal(LoanFixtures.memberAuthentication()))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(loanQueryService);
    }

    @Test
    void renewReturns200WithTheRenewedLoan() throws Exception {
        // Arrange
        when(loanCommandService.renew(LoanFixtures.member(), 7L)).thenReturn(LoanFixtures.renewedResponse(7L, 1L));

        // Act + Assert
        mockMvc.perform(patch("/api/loans/7/renew").principal(LoanFixtures.memberAuthentication()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.renewed").value(true))
                .andExpect(jsonPath("$.dueDate").value("2026-02-12"));
    }

    @Test
    void renewReturns404WhenTheLoanIsMissingOrNotMine() throws Exception {
        // Arrange
        when(loanCommandService.renew(LoanFixtures.member(), 99L)).thenThrow(new LoanNotFoundException(99L));

        // Act + Assert
        mockMvc.perform(patch("/api/loans/99/renew").principal(LoanFixtures.memberAuthentication()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Loan with id 99 was not found"))
                .andExpect(jsonPath("$.instance").value("/api/loans/99/renew"));
    }

    static Stream<Arguments> renewConflicts() {
        return Stream.of(
                Arguments.of(new LoanAlreadyRenewedException(7L), "Loan 7 was already renewed once"),
                Arguments.of(new LoanOverdueException(7L), "Loan 7 is overdue and cannot be renewed"),
                Arguments.of(new LoanAlreadyReturnedException(7L), "Loan 7 was already returned"));
    }

    @ParameterizedTest
    @MethodSource("renewConflicts")
    void renewReturns409WithTheRuleMessage(RuntimeException exception, String message) throws Exception {
        // Arrange
        when(loanCommandService.renew(LoanFixtures.member(), 7L)).thenThrow(exception);

        // Act + Assert
        mockMvc.perform(patch("/api/loans/7/renew").principal(LoanFixtures.memberAuthentication()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(message))
                .andExpect(jsonPath("$.instance").value("/api/loans/7/renew"));
    }

    @Test
    void renewReturns400WhenTheIdIsNotANumber() throws Exception {
        // Act + Assert
        mockMvc.perform(patch("/api/loans/abc/renew").principal(LoanFixtures.memberAuthentication()))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(loanCommandService);
    }
}
