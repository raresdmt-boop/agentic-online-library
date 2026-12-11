package ro.mycode.onlinelibrary.loans.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ro.mycode.onlinelibrary.books.BookFixtures;
import ro.mycode.onlinelibrary.loans.LoanFixtures;
import ro.mycode.onlinelibrary.loans.dto.LoanResponse;
import ro.mycode.onlinelibrary.loans.model.LoanStatus;
import ro.mycode.onlinelibrary.loans.repository.LoanRepository;

@ExtendWith(MockitoExtension.class)
class LoanQueryServiceTest {

    @Mock
    private LoanRepository loanRepository;

    private LoanQueryServiceImpl loanQueryService;

    @BeforeEach
    void createService() {
        Clock clock = Clock.fixed(Instant.parse("2026-01-15T10:00:00Z"), ZoneOffset.UTC);
        loanQueryService = new LoanQueryServiceImpl(loanRepository, clock);
    }

    @Test
    void listMineMapsEachLoanWithItsStatusLateDaysAndFineAtTheClockDate() {
        // Arrange
        when(loanRepository.findByMemberIdOrderByBorrowedAtDescIdDesc(LoanFixtures.MEMBER_ID)).thenReturn(List.of(
                LoanFixtures.activeLoan(3L, BookFixtures.ion(1L)),
                LoanFixtures.overdueLoan(2L, BookFixtures.mara(2L)),
                LoanFixtures.returnedLoan(1L, BookFixtures.ion(1L), LoanFixtures.TODAY.minusDays(1), "10.00")));

        // Act
        List<LoanResponse> loans = loanQueryService.listMine(LoanFixtures.member());

        // Assert
        assertThat(loans).extracting(LoanResponse::id).containsExactly(3L, 2L, 1L);
        assertThat(loans).extracting(LoanResponse::status)
                .containsExactly(LoanStatus.ACTIVE, LoanStatus.OVERDUE, LoanStatus.RETURNED);
        assertThat(loans).extracting(LoanResponse::daysLate).containsExactly(0, 6, 5);
        assertThat(loans).extracting(LoanResponse::fine)
                .containsExactly(new BigDecimal("0.00"), new BigDecimal("12.00"), new BigDecimal("10.00"));
        assertThat(loans.get(1).bookTitle()).isEqualTo("Mara");
    }

    @Test
    void listMineReturnsAnEmptyListWhenTheMemberHasNoLoans() {
        // Arrange
        when(loanRepository.findByMemberIdOrderByBorrowedAtDescIdDesc(LoanFixtures.MEMBER_ID)).thenReturn(List.of());

        // Act + Assert
        assertThat(loanQueryService.listMine(LoanFixtures.member())).isEmpty();
    }
}
