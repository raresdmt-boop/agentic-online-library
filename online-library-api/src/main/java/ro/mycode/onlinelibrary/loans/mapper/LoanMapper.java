package ro.mycode.onlinelibrary.loans.mapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import ro.mycode.onlinelibrary.books.model.Book;
import ro.mycode.onlinelibrary.loans.dto.LoanResponse;
import ro.mycode.onlinelibrary.loans.model.Loan;
import ro.mycode.onlinelibrary.loans.rules.LoanRules;
import ro.mycode.onlinelibrary.users.model.CurrentUser;

public final class LoanMapper {

    private LoanMapper() {
    }

    public static Loan toEntity(CurrentUser member, Book book, LocalDate borrowedAt) {
        return Loan.builder()
                .memberId(member.id())
                .memberEmail(member.email())
                .memberName(member.fullName())
                .book(book)
                .borrowedAt(borrowedAt)
                .dueDate(LoanRules.dueDateFor(borrowedAt))
                .renewed(false)
                .fine(BigDecimal.ZERO.setScale(2))
                .build();
    }

    public static LoanResponse toResponse(Loan loan, LocalDate today) {
        return new LoanResponse(
                loan.getId(),
                LoanRules.statusOf(loan, today),
                loan.getBorrowedAt(),
                loan.getDueDate(),
                loan.getReturnedAt(),
                loan.isRenewed(),
                LoanRules.daysLate(loan, today),
                LoanRules.fineOf(loan, today),
                loan.getMemberEmail(),
                loan.getMemberName(),
                loan.getBook().getId(),
                loan.getBook().getTitle());
    }
}
