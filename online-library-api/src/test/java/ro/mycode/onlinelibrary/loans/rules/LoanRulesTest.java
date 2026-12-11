package ro.mycode.onlinelibrary.loans.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import ro.mycode.onlinelibrary.books.BookFixtures;
import ro.mycode.onlinelibrary.books.model.Book;
import ro.mycode.onlinelibrary.loans.LoanFixtures;
import ro.mycode.onlinelibrary.loans.exceptions.BookAlreadyBorrowedException;
import ro.mycode.onlinelibrary.loans.exceptions.BookNotAvailableException;
import ro.mycode.onlinelibrary.loans.exceptions.LoanAlreadyRenewedException;
import ro.mycode.onlinelibrary.loans.exceptions.LoanAlreadyReturnedException;
import ro.mycode.onlinelibrary.loans.exceptions.LoanLimitReachedException;
import ro.mycode.onlinelibrary.loans.exceptions.LoanOverdueException;
import ro.mycode.onlinelibrary.loans.exceptions.MemberHasOverdueLoanException;
import ro.mycode.onlinelibrary.loans.model.Loan;
import ro.mycode.onlinelibrary.loans.model.LoanStatus;

class LoanRulesTest {

    private static final LocalDate TODAY = LoanFixtures.TODAY;

    @Test
    void dueDateIsFourteenDaysAfterBorrowingDay() {
        // Act + Assert
        assertThat(LoanRules.dueDateFor(LocalDate.of(2026, 3, 1))).isEqualTo(LocalDate.of(2026, 3, 15));
    }

    @Test
    void renewalAddsFourteenDaysToTheDueDate() {
        // Act + Assert
        assertThat(LoanRules.renewedDueDate(LocalDate.of(2026, 3, 15))).isEqualTo(LocalDate.of(2026, 3, 29));
    }

    @Test
    void loanIsActiveOnTheDueDateAndOverdueTheDayAfter() {
        // Arrange
        Loan loan = LoanFixtures.loan(1L, LoanFixtures.ion(), TODAY.minusDays(14), TODAY);

        // Act + Assert
        assertThat(LoanRules.statusOf(loan, TODAY)).isEqualTo(LoanStatus.ACTIVE);
        assertThat(LoanRules.daysLate(loan, TODAY)).isZero();
        assertThat(LoanRules.statusOf(loan, TODAY.plusDays(1))).isEqualTo(LoanStatus.OVERDUE);
        assertThat(LoanRules.daysLate(loan, TODAY.plusDays(1))).isEqualTo(1);
        assertThat(LoanRules.fineOf(loan, TODAY.plusDays(1))).isEqualByComparingTo("2.00");
    }

    @Test
    void notReturnedOverdueLoanShowsTheFineUntilToday() {
        // Arrange
        Loan loan = LoanFixtures.overdueLoan(1L, LoanFixtures.ion());

        // Act + Assert
        assertThat(LoanRules.statusOf(loan, TODAY)).isEqualTo(LoanStatus.OVERDUE);
        assertThat(LoanRules.daysLate(loan, TODAY)).isEqualTo(6);
        assertThat(LoanRules.fineOf(loan, TODAY)).isEqualTo(new BigDecimal("12.00"));
    }

    @Test
    void returnedLoanIsReturnedAndCountsLateDaysUntilTheReturnDay() {
        // Arrange
        Loan loan = LoanFixtures.returnedLoan(1L, LoanFixtures.ion(), TODAY.minusDays(1), "10.00");

        // Act + Assert
        assertThat(LoanRules.statusOf(loan, TODAY)).isEqualTo(LoanStatus.RETURNED);
        assertThat(LoanRules.daysLate(loan, TODAY)).isEqualTo(5);
        assertThat(LoanRules.fineOf(loan, TODAY)).isEqualTo(new BigDecimal("10.00"));
    }

    @Test
    void loanReturnedOnTheDueDateHasNoLateDaysAndNoFine() {
        // Arrange
        Loan loan = LoanFixtures.returnedLoan(1L, LoanFixtures.ion(), TODAY.minusDays(6), "0.00");

        // Act + Assert
        assertThat(LoanRules.daysLate(loan, TODAY)).isZero();
        assertThat(LoanRules.fineOf(loan, TODAY)).isEqualByComparingTo("0.00");
    }

    @Test
    void fineIsTwoLeiPerLateDayWithTwoDecimals() {
        // Act + Assert
        assertThat(LoanRules.fineFor(0)).isEqualTo(new BigDecimal("0.00"));
        assertThat(LoanRules.fineFor(5)).isEqualTo(new BigDecimal("10.00"));
    }

    @Test
    void borrowIsAllowedWithTwoLoansNotReturnedAndTheLastFreeCopy() {
        // Arrange
        Book ion = BookFixtures.ion(1L);
        List<Loan> loans = List.of(LoanFixtures.activeLoan(10L, BookFixtures.mara(2L)),
                LoanFixtures.loan(11L, BookFixtures.mara(3L), TODAY.minusDays(14), TODAY));

        // Act + Assert
        assertThatCode(() -> LoanRules.checkCanBorrow(ion, loans, 2, TODAY)).doesNotThrowAnyException();
    }

    @Test
    void borrowIsRefusedWhenTheMemberHasAnOverdueLoan() {
        // Arrange
        List<Loan> loans = List.of(LoanFixtures.overdueLoan(10L, BookFixtures.mara(2L)));

        // Act + Assert
        assertThatThrownBy(() -> LoanRules.checkCanBorrow(BookFixtures.ion(1L), loans, 0, TODAY))
                .isInstanceOf(MemberHasOverdueLoanException.class)
                .hasMessage("You have an overdue loan and cannot borrow another book");
    }

    @Test
    void borrowIsRefusedAtThreeLoansNotReturned() {
        // Arrange
        List<Loan> loans = List.of(LoanFixtures.activeLoan(10L, BookFixtures.mara(2L)),
                LoanFixtures.activeLoan(11L, BookFixtures.mara(3L)),
                LoanFixtures.activeLoan(12L, BookFixtures.mara(4L)));

        // Act + Assert
        assertThatThrownBy(() -> LoanRules.checkCanBorrow(BookFixtures.ion(1L), loans, 0, TODAY))
                .isInstanceOf(LoanLimitReachedException.class)
                .hasMessage("You already have 3 loans not returned");
    }

    @Test
    void borrowIsRefusedWhenTheMemberAlreadyHasTheBook() {
        // Arrange
        List<Loan> loans = List.of(LoanFixtures.activeLoan(10L, BookFixtures.ion(1L)));

        // Act + Assert
        assertThatThrownBy(() -> LoanRules.checkCanBorrow(BookFixtures.ion(1L), loans, 1, TODAY))
                .isInstanceOf(BookAlreadyBorrowedException.class)
                .hasMessage("You have already borrowed the book 'Ion' and have not returned it");
    }

    @Test
    void borrowIsRefusedWhenEveryCopyIsOut() {
        // Act + Assert
        assertThatThrownBy(() -> LoanRules.checkCanBorrow(BookFixtures.ion(1L), List.of(), 3, TODAY))
                .isInstanceOf(BookNotAvailableException.class)
                .hasMessage("Book 'Ion' has no copy available");
    }

    @Test
    void renewIsAllowedOnTheDueDate() {
        // Arrange
        Loan loan = LoanFixtures.loan(1L, LoanFixtures.ion(), TODAY.minusDays(14), TODAY);

        // Act + Assert
        assertThatCode(() -> LoanRules.checkCanRenew(loan, TODAY)).doesNotThrowAnyException();
    }

    @Test
    void renewIsRefusedWhenAlreadyRenewed() {
        // Arrange
        Loan loan = LoanFixtures.activeLoan(1L, LoanFixtures.ion());
        loan.setRenewed(true);

        // Act + Assert
        assertThatThrownBy(() -> LoanRules.checkCanRenew(loan, TODAY))
                .isInstanceOf(LoanAlreadyRenewedException.class)
                .hasMessage("Loan 1 was already renewed once");
    }

    @Test
    void renewIsRefusedWhenOverdue() {
        // Arrange
        Loan loan = LoanFixtures.loan(1L, LoanFixtures.ion(), TODAY.minusDays(15), TODAY.minusDays(1));

        // Act + Assert
        assertThatThrownBy(() -> LoanRules.checkCanRenew(loan, TODAY))
                .isInstanceOf(LoanOverdueException.class)
                .hasMessage("Loan 1 is overdue and cannot be renewed");
    }

    @Test
    void renewAndReturnAreRefusedWhenAlreadyReturned() {
        // Arrange
        Loan loan = LoanFixtures.returnedLoan(1L, LoanFixtures.ion(), TODAY, "12.00");

        // Act + Assert
        assertThatThrownBy(() -> LoanRules.checkCanRenew(loan, TODAY))
                .isInstanceOf(LoanAlreadyReturnedException.class)
                .hasMessage("Loan 1 was already returned");
        assertThatThrownBy(() -> LoanRules.checkCanReturn(loan))
                .isInstanceOf(LoanAlreadyReturnedException.class);
    }

    @Test
    void returnIsAllowedForALoanNotReturned() {
        // Act + Assert
        assertThatCode(() -> LoanRules.checkCanReturn(LoanFixtures.overdueLoan(1L, LoanFixtures.ion())))
                .doesNotThrowAnyException();
    }
}
