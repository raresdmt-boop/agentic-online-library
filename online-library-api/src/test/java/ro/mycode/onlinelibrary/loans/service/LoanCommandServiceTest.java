package ro.mycode.onlinelibrary.loans.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ro.mycode.onlinelibrary.books.BookFixtures;
import ro.mycode.onlinelibrary.books.exceptions.BookNotFoundException;
import ro.mycode.onlinelibrary.books.model.Book;
import ro.mycode.onlinelibrary.books.repository.BookRepository;
import ro.mycode.onlinelibrary.loans.LoanFixtures;
import ro.mycode.onlinelibrary.loans.dto.LoanResponse;
import ro.mycode.onlinelibrary.loans.exceptions.BookAlreadyBorrowedException;
import ro.mycode.onlinelibrary.loans.exceptions.BookNotAvailableException;
import ro.mycode.onlinelibrary.loans.exceptions.LoanAlreadyRenewedException;
import ro.mycode.onlinelibrary.loans.exceptions.LoanAlreadyReturnedException;
import ro.mycode.onlinelibrary.loans.exceptions.LoanLimitReachedException;
import ro.mycode.onlinelibrary.loans.exceptions.LoanNotFoundException;
import ro.mycode.onlinelibrary.loans.exceptions.LoanOverdueException;
import ro.mycode.onlinelibrary.loans.exceptions.MemberHasOverdueLoanException;
import ro.mycode.onlinelibrary.loans.model.Loan;
import ro.mycode.onlinelibrary.loans.model.LoanStatus;
import ro.mycode.onlinelibrary.loans.repository.LoanRepository;
import ro.mycode.onlinelibrary.loans.repository.MemberLockRepository;

@ExtendWith(MockitoExtension.class)
class LoanCommandServiceTest {

    @Mock
    private LoanRepository loanRepository;

    @Mock
    private BookRepository bookRepository;

    @Mock
    private MemberLockRepository memberLockRepository;

    private LoanCommandServiceImpl loanCommandService;

    @BeforeEach
    void createService() {
        Clock clock = Clock.fixed(Instant.parse("2026-01-15T10:00:00Z"), ZoneOffset.UTC);
        loanCommandService = new LoanCommandServiceImpl(loanRepository, bookRepository, memberLockRepository, clock);
    }

    @Test
    void borrowSavesALoanForFourteenDaysAfterLockingTheBook() {
        // Arrange
        Book ion = BookFixtures.ion(1L);
        when(bookRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(ion));
        when(loanRepository.save(any(Loan.class))).thenAnswer(invocation -> {
            Loan loan = invocation.getArgument(0);
            loan.setId(7L);
            return loan;
        });

        // Act
        LoanResponse response = loanCommandService.borrow(LoanFixtures.member(), 1L);

        // Assert
        InOrder order = inOrder(memberLockRepository, bookRepository, loanRepository);
        order.verify(memberLockRepository).ensureExists(LoanFixtures.MEMBER_ID);
        order.verify(memberLockRepository).findByMemberIdForUpdate(LoanFixtures.MEMBER_ID);
        order.verify(bookRepository).findByIdForUpdate(1L);
        order.verify(loanRepository).findByMemberIdAndReturnedAtIsNull(LoanFixtures.MEMBER_ID);
        order.verify(loanRepository).countByBookIdAndReturnedAtIsNull(1L);
        order.verify(loanRepository).save(any(Loan.class));
        ArgumentCaptor<Loan> saved = ArgumentCaptor.forClass(Loan.class);
        verify(loanRepository).save(saved.capture());
        assertThat(saved.getValue().getMemberId()).isEqualTo(LoanFixtures.MEMBER_ID);
        assertThat(saved.getValue().getMemberEmail()).isEqualTo("member@library.test");
        assertThat(saved.getValue().getMemberName()).isEqualTo("Member One");
        assertThat(saved.getValue().getBook()).isSameAs(ion);
        assertThat(saved.getValue().getBorrowedAt()).isEqualTo(LocalDate.of(2026, 1, 15));
        assertThat(saved.getValue().getDueDate()).isEqualTo(LocalDate.of(2026, 1, 29));
        assertThat(saved.getValue().getReturnedAt()).isNull();
        assertThat(saved.getValue().isRenewed()).isFalse();
        assertThat(response.id()).isEqualTo(7L);
        assertThat(response.status()).isEqualTo(LoanStatus.ACTIVE);
        assertThat(response.daysLate()).isZero();
        assertThat(response.bookTitle()).isEqualTo("Ion");
    }

    @Test
    void borrowAllowsTheLastFreeCopyAndTheThirdLoan() {
        // Arrange
        Book ion = BookFixtures.ion(1L);
        when(bookRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(ion));
        when(loanRepository.findByMemberIdAndReturnedAtIsNull(LoanFixtures.MEMBER_ID)).thenReturn(List.of(
                LoanFixtures.activeLoan(10L, BookFixtures.mara(2L)),
                LoanFixtures.activeLoan(11L, BookFixtures.mara(3L))));
        when(loanRepository.countByBookIdAndReturnedAtIsNull(1L)).thenReturn(2L);
        when(loanRepository.save(any(Loan.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // Act
        LoanResponse response = loanCommandService.borrow(LoanFixtures.member(), 1L);

        // Assert
        assertThat(response.status()).isEqualTo(LoanStatus.ACTIVE);
        verify(loanRepository).save(any(Loan.class));
    }

    @Test
    void renewAndReturnDoNotTouchTheMemberLock() {
        // Arrange
        Loan loan = LoanFixtures.activeLoan(7L, BookFixtures.ion(1L));
        when(loanRepository.findByIdAndMemberIdForUpdate(7L, LoanFixtures.MEMBER_ID)).thenReturn(Optional.of(loan));
        when(loanRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(loan));
        when(loanRepository.save(loan)).thenReturn(loan);

        // Act
        loanCommandService.renew(LoanFixtures.member(), 7L);
        loanCommandService.returnLoan(7L);

        // Assert
        verifyNoInteractions(memberLockRepository);
    }

    @Test
    void borrowThrowsWhenTheBookIsMissing() {
        // Arrange
        when(bookRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

        // Act + Assert
        assertThatThrownBy(() -> loanCommandService.borrow(LoanFixtures.member(), 99L))
                .isInstanceOf(BookNotFoundException.class)
                .hasMessage("Book with id 99 was not found");
        verify(loanRepository, never()).save(any(Loan.class));
    }

    @Test
    void borrowThrowsWhenTheMemberHasAnOverdueLoan() {
        // Arrange
        when(bookRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(BookFixtures.ion(1L)));
        when(loanRepository.findByMemberIdAndReturnedAtIsNull(LoanFixtures.MEMBER_ID))
                .thenReturn(List.of(LoanFixtures.overdueLoan(10L, BookFixtures.mara(2L))));

        // Act + Assert
        assertThatThrownBy(() -> loanCommandService.borrow(LoanFixtures.member(), 1L))
                .isInstanceOf(MemberHasOverdueLoanException.class);
        verify(loanRepository, never()).save(any(Loan.class));
    }

    @Test
    void borrowThrowsWhenTheMemberAlreadyHasThreeLoansNotReturned() {
        // Arrange
        when(bookRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(BookFixtures.ion(1L)));
        when(loanRepository.findByMemberIdAndReturnedAtIsNull(LoanFixtures.MEMBER_ID)).thenReturn(List.of(
                LoanFixtures.activeLoan(10L, BookFixtures.mara(2L)),
                LoanFixtures.activeLoan(11L, BookFixtures.mara(3L)),
                LoanFixtures.activeLoan(12L, BookFixtures.mara(4L))));

        // Act + Assert
        assertThatThrownBy(() -> loanCommandService.borrow(LoanFixtures.member(), 1L))
                .isInstanceOf(LoanLimitReachedException.class);
        verify(loanRepository, never()).save(any(Loan.class));
    }

    @Test
    void borrowThrowsWhenTheMemberAlreadyHasThisBook() {
        // Arrange
        when(bookRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(BookFixtures.ion(1L)));
        when(loanRepository.findByMemberIdAndReturnedAtIsNull(LoanFixtures.MEMBER_ID))
                .thenReturn(List.of(LoanFixtures.activeLoan(10L, BookFixtures.ion(1L))));

        // Act + Assert
        assertThatThrownBy(() -> loanCommandService.borrow(LoanFixtures.member(), 1L))
                .isInstanceOf(BookAlreadyBorrowedException.class);
        verify(loanRepository, never()).save(any(Loan.class));
    }

    @Test
    void borrowThrowsWhenEveryCopyIsOut() {
        // Arrange
        when(bookRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(BookFixtures.ion(1L)));
        when(loanRepository.countByBookIdAndReturnedAtIsNull(1L)).thenReturn(3L);

        // Act + Assert
        assertThatThrownBy(() -> loanCommandService.borrow(LoanFixtures.member(), 1L))
                .isInstanceOf(BookNotAvailableException.class);
        verify(loanRepository, never()).save(any(Loan.class));
    }

    @Test
    void renewMovesTheDueDateByFourteenDaysAndMarksTheLoanRenewed() {
        // Arrange
        Loan loan = LoanFixtures.activeLoan(7L, BookFixtures.ion(1L));
        when(loanRepository.findByIdAndMemberIdForUpdate(7L, LoanFixtures.MEMBER_ID)).thenReturn(Optional.of(loan));
        when(loanRepository.save(loan)).thenReturn(loan);

        // Act
        LoanResponse response = loanCommandService.renew(LoanFixtures.member(), 7L);

        // Assert
        assertThat(loan.getDueDate()).isEqualTo(LocalDate.of(2026, 2, 12));
        assertThat(loan.isRenewed()).isTrue();
        assertThat(response.dueDate()).isEqualTo(LocalDate.of(2026, 2, 12));
        assertThat(response.renewed()).isTrue();
        assertThat(response.status()).isEqualTo(LoanStatus.ACTIVE);
    }

    @Test
    void renewIsAllowedOnTheDueDateItself() {
        // Arrange
        Loan loan = LoanFixtures.loan(7L, BookFixtures.ion(1L), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 15));
        when(loanRepository.findByIdAndMemberIdForUpdate(7L, LoanFixtures.MEMBER_ID)).thenReturn(Optional.of(loan));
        when(loanRepository.save(loan)).thenReturn(loan);

        // Act
        LoanResponse response = loanCommandService.renew(LoanFixtures.member(), 7L);

        // Assert
        assertThat(response.dueDate()).isEqualTo(LocalDate.of(2026, 1, 29));
    }

    @Test
    void renewThrowsWhenTheLoanIsMissingOrNotTheMembers() {
        // Arrange
        when(loanRepository.findByIdAndMemberIdForUpdate(7L, LoanFixtures.MEMBER_ID)).thenReturn(Optional.empty());

        // Act + Assert
        assertThatThrownBy(() -> loanCommandService.renew(LoanFixtures.member(), 7L))
                .isInstanceOf(LoanNotFoundException.class)
                .hasMessage("Loan with id 7 was not found");
        verify(loanRepository, never()).save(any(Loan.class));
    }

    @Test
    void renewThrowsAndKeepsTheLoanWhenItWasAlreadyRenewed() {
        // Arrange
        Loan loan = LoanFixtures.activeLoan(7L, BookFixtures.ion(1L));
        loan.setRenewed(true);
        when(loanRepository.findByIdAndMemberIdForUpdate(7L, LoanFixtures.MEMBER_ID)).thenReturn(Optional.of(loan));

        // Act + Assert
        assertThatThrownBy(() -> loanCommandService.renew(LoanFixtures.member(), 7L))
                .isInstanceOf(LoanAlreadyRenewedException.class);
        assertThat(loan.getDueDate()).isEqualTo(LocalDate.of(2026, 1, 29));
        verify(loanRepository, never()).save(any(Loan.class));
    }

    @Test
    void renewThrowsAndKeepsTheLoanWhenItIsOverdue() {
        // Arrange
        Loan loan = LoanFixtures.overdueLoan(7L, BookFixtures.ion(1L));
        when(loanRepository.findByIdAndMemberIdForUpdate(7L, LoanFixtures.MEMBER_ID)).thenReturn(Optional.of(loan));

        // Act + Assert
        assertThatThrownBy(() -> loanCommandService.renew(LoanFixtures.member(), 7L))
                .isInstanceOf(LoanOverdueException.class);
        assertThat(loan.isRenewed()).isFalse();
        verify(loanRepository, never()).save(any(Loan.class));
    }

    @Test
    void renewThrowsAndKeepsTheLoanWhenItWasReturned() {
        // Arrange
        Loan loan = LoanFixtures.returnedLoan(7L, BookFixtures.ion(1L), LocalDate.of(2026, 1, 10), "0.00");
        loan.setDueDate(LocalDate.of(2026, 1, 20));
        when(loanRepository.findByIdAndMemberIdForUpdate(7L, LoanFixtures.MEMBER_ID)).thenReturn(Optional.of(loan));

        // Act + Assert
        assertThatThrownBy(() -> loanCommandService.renew(LoanFixtures.member(), 7L))
                .isInstanceOf(LoanAlreadyReturnedException.class);
        assertThat(loan.getDueDate()).isEqualTo(LocalDate.of(2026, 1, 20));
        verify(loanRepository, never()).save(any(Loan.class));
    }

    @Test
    void returnClosesTheLoanTodayWithNoFineWhenOnTime() {
        // Arrange
        Loan loan = LoanFixtures.activeLoan(7L, BookFixtures.ion(1L));
        when(loanRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(loan));
        when(loanRepository.save(loan)).thenReturn(loan);

        // Act
        LoanResponse response = loanCommandService.returnLoan(7L);

        // Assert
        assertThat(loan.getReturnedAt()).isEqualTo(LocalDate.of(2026, 1, 15));
        assertThat(loan.getFine()).isEqualByComparingTo("0.00");
        assertThat(response.status()).isEqualTo(LoanStatus.RETURNED);
        assertThat(response.daysLate()).isZero();
        assertThat(response.fine()).isEqualByComparingTo("0.00");
    }

    @Test
    void returnOnTheDueDateHasNoFine() {
        // Arrange
        Loan loan = LoanFixtures.loan(7L, BookFixtures.ion(1L), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 15));
        when(loanRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(loan));
        when(loanRepository.save(loan)).thenReturn(loan);

        // Act
        LoanResponse response = loanCommandService.returnLoan(7L);

        // Assert
        assertThat(response.daysLate()).isZero();
        assertThat(loan.getFine()).isEqualByComparingTo("0.00");
    }

    @Test
    void returnFiveDaysAfterTheDueDateStoresTwoLeiPerLateDay() {
        // Arrange
        Loan loan = LoanFixtures.loan(7L, BookFixtures.ion(1L), LocalDate.of(2025, 12, 27), LocalDate.of(2026, 1, 10));
        when(loanRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(loan));
        when(loanRepository.save(loan)).thenReturn(loan);

        // Act
        LoanResponse response = loanCommandService.returnLoan(7L);

        // Assert
        assertThat(loan.getFine()).isEqualTo(new java.math.BigDecimal("10.00"));
        assertThat(response.status()).isEqualTo(LoanStatus.RETURNED);
        assertThat(response.daysLate()).isEqualTo(5);
        assertThat(response.fine()).isEqualTo(new java.math.BigDecimal("10.00"));
    }

    @Test
    void returnThrowsWhenTheLoanIsMissing() {
        // Arrange
        when(loanRepository.findByIdForUpdate(7L)).thenReturn(Optional.empty());

        // Act + Assert
        assertThatThrownBy(() -> loanCommandService.returnLoan(7L))
                .isInstanceOf(LoanNotFoundException.class);
        verify(loanRepository, never()).save(any(Loan.class));
    }

    @Test
    void returnThrowsAndKeepsTheLoanWhenItWasAlreadyReturned() {
        // Arrange
        Loan loan = LoanFixtures.returnedLoan(7L, BookFixtures.ion(1L), LocalDate.of(2026, 1, 12), "12.00");
        when(loanRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(loan));

        // Act + Assert
        assertThatThrownBy(() -> loanCommandService.returnLoan(7L))
                .isInstanceOf(LoanAlreadyReturnedException.class)
                .hasMessage("Loan 7 was already returned");
        assertThat(loan.getReturnedAt()).isEqualTo(LocalDate.of(2026, 1, 12));
        assertThat(loan.getFine()).isEqualByComparingTo("12.00");
        verify(loanRepository, never()).save(any(Loan.class));
    }
}
