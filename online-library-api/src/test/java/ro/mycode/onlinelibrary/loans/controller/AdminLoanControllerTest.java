package ro.mycode.onlinelibrary.loans.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import ro.mycode.onlinelibrary.loans.LoanFixtures;
import ro.mycode.onlinelibrary.loans.dto.LoanSearchRequest;
import ro.mycode.onlinelibrary.loans.model.LoanStatus;
import ro.mycode.onlinelibrary.loans.exceptions.LoanAlreadyReturnedException;
import ro.mycode.onlinelibrary.loans.exceptions.LoanNotFoundException;
import ro.mycode.onlinelibrary.loans.service.LoanCommandService;
import ro.mycode.onlinelibrary.loans.service.LoanQueryService;
import ro.mycode.onlinelibrary.system.PageResponse;

@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(AdminLoanController.class)
class AdminLoanControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private LoanQueryService loanQueryService;

    @MockitoBean
    private LoanCommandService loanCommandService;

    @Test
    void searchUsesDefaultsAndReturnsThePage() throws Exception {
        // Arrange
        when(loanQueryService.search(new LoanSearchRequest(null, 0, 12))).thenReturn(
                new PageResponse<>(List.of(LoanFixtures.activeResponse(7L, 1L)), 0, 12, 1, 1));

        // Act + Assert
        mockMvc.perform(get("/api/admin/loans"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(7))
                .andExpect(jsonPath("$.content[0].memberEmail").value("member@library.test"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(12))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    void searchPassesAllParametersToTheService() throws Exception {
        // Act
        mockMvc.perform(get("/api/admin/loans?status=OVERDUE&page=2&size=50")).andExpect(status().isOk());

        // Assert
        verify(loanQueryService).search(new LoanSearchRequest(LoanStatus.OVERDUE, 2, 50));
    }

    @Test
    void searchReturns200WithAnEmptyContentWhenNothingMatches() throws Exception {
        // Arrange
        when(loanQueryService.search(new LoanSearchRequest(LoanStatus.RETURNED, 0, 12)))
                .thenReturn(new PageResponse<>(List.of(), 0, 12, 0, 0));

        // Act + Assert
        mockMvc.perform(get("/api/admin/loans?status=RETURNED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @ParameterizedTest
    @CsvSource({"page, -1", "page, abc", "page, 2147483647", "size, 0", "size, 51", "size, abc", "status, abc",
            "status, active"})
    void searchReturns400ForInvalidParameter(String name, String value) throws Exception {
        // Act + Assert
        mockMvc.perform(get("/api/admin/loans").param(name, value))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors." + name).exists());
        verifyNoInteractions(loanQueryService);
    }

    @Test
    void returnReturns200WithTheReturnedLoanAndTheFine() throws Exception {
        // Arrange
        when(loanCommandService.returnLoan(7L)).thenReturn(LoanFixtures.returnedResponse(7L, 1L));

        // Act + Assert
        mockMvc.perform(patch("/api/admin/loans/7/return"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.status").value("RETURNED"))
                .andExpect(jsonPath("$.returnedAt").value("2026-01-15"))
                .andExpect(jsonPath("$.daysLate").value(5))
                .andExpect(jsonPath("$.fine").value(10.00));
    }

    @Test
    void returnReturns404WhenTheLoanIsMissing() throws Exception {
        // Arrange
        when(loanCommandService.returnLoan(99L)).thenThrow(new LoanNotFoundException(99L));

        // Act + Assert
        mockMvc.perform(patch("/api/admin/loans/99/return"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Loan with id 99 was not found"))
                .andExpect(jsonPath("$.instance").value("/api/admin/loans/99/return"));
    }

    @Test
    void returnReturns409WhenTheLoanWasAlreadyReturned() throws Exception {
        // Arrange
        when(loanCommandService.returnLoan(7L)).thenThrow(new LoanAlreadyReturnedException(7L));

        // Act + Assert
        mockMvc.perform(patch("/api/admin/loans/7/return"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Loan 7 was already returned"))
                .andExpect(jsonPath("$.instance").value("/api/admin/loans/7/return"));
    }

    @Test
    void returnReturns400WhenTheIdIsNotANumber() throws Exception {
        // Act + Assert
        mockMvc.perform(patch("/api/admin/loans/abc/return"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(loanCommandService);
    }
}
