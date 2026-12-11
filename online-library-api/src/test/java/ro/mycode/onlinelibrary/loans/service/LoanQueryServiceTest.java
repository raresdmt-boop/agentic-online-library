package ro.mycode.onlinelibrary.loans.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import ro.mycode.onlinelibrary.books.BookFixtures;
import ro.mycode.onlinelibrary.loans.LoanFixtures;
import ro.mycode.onlinelibrary.loans.dto.LoanResponse;
import ro.mycode.onlinelibrary.loans.dto.LoanSearchRequest;
import ro.mycode.onlinelibrary.loans.exceptions.LoanNotFoundException;
import ro.mycode.onlinelibrary.loans.model.LoanStatus;
import ro.mycode.onlinelibrary.loans.repository.LoanRepository;
import ro.mycode.onlinelibrary.system.PageResponse;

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

    @Test
    void getMineReturnsTheLoanOfTheMember() {
        // Arrange
        when(loanRepository.findByIdAndMemberId(2L, LoanFixtures.MEMBER_ID))
                .thenReturn(Optional.of(LoanFixtures.overdueLoan(2L, BookFixtures.mara(2L))));

        // Act
        LoanResponse loan = loanQueryService.getMine(LoanFixtures.member(), 2L);

        // Assert
        assertThat(loan.id()).isEqualTo(2L);
        assertThat(loan.status()).isEqualTo(LoanStatus.OVERDUE);
        assertThat(loan.daysLate()).isEqualTo(6);
        assertThat(loan.fine()).isEqualTo(new BigDecimal("12.00"));
    }

    @Test
    void getMineThrowsWhenTheLoanIsMissingOrBelongsToAnotherMember() {
        // Arrange
        when(loanRepository.findByIdAndMemberId(2L, LoanFixtures.OTHER_MEMBER_ID)).thenReturn(Optional.empty());

        // Act + Assert
        assertThatThrownBy(() -> loanQueryService.getMine(LoanFixtures.otherMember(), 2L))
                .isInstanceOf(LoanNotFoundException.class)
                .hasMessage("Loan with id 2 was not found");
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchAsksForTheRequestedPageNewestFirstWithIdAsTieBreakerAndMapsTheTotals() {
        // Arrange
        Pageable expected = PageRequest.of(1, 2, Sort.by(Sort.Direction.DESC, "borrowedAt")
                .and(Sort.by(Sort.Direction.DESC, "id")));
        when(loanRepository.findAll(any(Specification.class), eq(expected))).thenReturn(new PageImpl<>(
                List.of(LoanFixtures.overdueLoan(2L, BookFixtures.mara(2L))), expected, 3));

        // Act
        PageResponse<LoanResponse> page = loanQueryService.search(
                new LoanSearchRequest(LoanStatus.OVERDUE, 1, 2));

        // Assert
        assertThat(page.content()).extracting(LoanResponse::id).containsExactly(2L);
        assertThat(page.content().getFirst().status()).isEqualTo(LoanStatus.OVERDUE);
        assertThat(page.content().getFirst().fine()).isEqualTo(new BigDecimal("12.00"));
        assertThat(page.page()).isEqualTo(1);
        assertThat(page.size()).isEqualTo(2);
        assertThat(page.totalElements()).isEqualTo(3);
        assertThat(page.totalPages()).isEqualTo(2);
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchReturnsAnEmptyPageWhenNothingMatches() {
        // Arrange
        Pageable expected = PageRequest.of(0, 12, Sort.by(Sort.Direction.DESC, "borrowedAt")
                .and(Sort.by(Sort.Direction.DESC, "id")));
        when(loanRepository.findAll(any(Specification.class), eq(expected)))
                .thenReturn(new PageImpl<>(List.of(), expected, 0));

        // Act
        PageResponse<LoanResponse> page = loanQueryService.search(new LoanSearchRequest(null, null, null));

        // Assert
        assertThat(page.content()).isEmpty();
        assertThat(page.totalElements()).isZero();
    }
}
