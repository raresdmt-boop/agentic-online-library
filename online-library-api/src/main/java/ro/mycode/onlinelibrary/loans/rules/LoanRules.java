package ro.mycode.onlinelibrary.loans.rules;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import ro.mycode.onlinelibrary.books.model.Book;
import ro.mycode.onlinelibrary.loans.exceptions.BookAlreadyBorrowedException;
import ro.mycode.onlinelibrary.loans.exceptions.BookNotAvailableException;
import ro.mycode.onlinelibrary.loans.exceptions.LoanAlreadyRenewedException;
import ro.mycode.onlinelibrary.loans.exceptions.LoanAlreadyReturnedException;
import ro.mycode.onlinelibrary.loans.exceptions.LoanLimitReachedException;
import ro.mycode.onlinelibrary.loans.exceptions.LoanOverdueException;
import ro.mycode.onlinelibrary.loans.exceptions.MemberHasOverdueLoanException;
import ro.mycode.onlinelibrary.loans.model.Loan;
import ro.mycode.onlinelibrary.loans.model.LoanStatus;

public final class LoanRules {

    public static final int LOAN_DAYS = 14;
    public static final int RENEWAL_DAYS = 14;
    public static final int MAX_LOANS_NOT_RETURNED = 3;
    public static final BigDecimal FINE_PER_DAY = new BigDecimal("2.00");

    private LoanRules() {
    }

    public static LocalDate dueDateFor(LocalDate borrowedAt) {
        return borrowedAt.plusDays(LOAN_DAYS);
    }

    public static LocalDate renewedDueDate(LocalDate dueDate) {
        return dueDate.plusDays(RENEWAL_DAYS);
    }

    public static LoanStatus statusOf(Loan loan, LocalDate today) {
        if (loan.getReturnedAt() != null) {
            return LoanStatus.RETURNED;
        }
        return today.isAfter(loan.getDueDate()) ? LoanStatus.OVERDUE : LoanStatus.ACTIVE;
    }

    public static int daysLate(Loan loan, LocalDate today) {
        LocalDate end = loan.getReturnedAt() != null ? loan.getReturnedAt() : today;
        return (int) Math.max(0, ChronoUnit.DAYS.between(loan.getDueDate(), end));
    }

    public static BigDecimal fineFor(int daysLate) {
        return FINE_PER_DAY.multiply(BigDecimal.valueOf(daysLate));
    }

    public static BigDecimal fineOf(Loan loan, LocalDate today) {
        if (loan.getReturnedAt() != null) {
            return loan.getFine();
        }
        return fineFor(daysLate(loan, today));
    }

    public static void checkCanBorrow(Book book, List<Loan> memberLoansNotReturned, long bookLoansNotReturned,
            LocalDate today) {
        if (memberLoansNotReturned.stream().anyMatch(loan -> statusOf(loan, today) == LoanStatus.OVERDUE)) {
            throw new MemberHasOverdueLoanException();
        }
        if (memberLoansNotReturned.size() >= MAX_LOANS_NOT_RETURNED) {
            throw new LoanLimitReachedException(MAX_LOANS_NOT_RETURNED);
        }
        if (memberLoansNotReturned.stream().anyMatch(loan -> loan.getBook().getId().equals(book.getId()))) {
            throw new BookAlreadyBorrowedException(book.getTitle());
        }
        if (bookLoansNotReturned >= book.getTotalCopies()) {
            throw new BookNotAvailableException(book.getTitle());
        }
    }

    public static void checkCanRenew(Loan loan, LocalDate today) {
        if (loan.getReturnedAt() != null) {
            throw new LoanAlreadyReturnedException(loan.getId());
        }
        if (loan.isRenewed()) {
            throw new LoanAlreadyRenewedException(loan.getId());
        }
        if (today.isAfter(loan.getDueDate())) {
            throw new LoanOverdueException(loan.getId());
        }
    }

    public static void checkCanReturn(Loan loan) {
        if (loan.getReturnedAt() != null) {
            throw new LoanAlreadyReturnedException(loan.getId());
        }
    }
}
