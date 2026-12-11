package ro.mycode.onlinelibrary.loans.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import ro.mycode.onlinelibrary.loans.model.LoanStatus;

public record LoanResponse(
        Long id,
        LoanStatus status,
        LocalDate borrowedAt,
        LocalDate dueDate,
        LocalDate returnedAt,
        boolean renewed,
        int daysLate,
        BigDecimal fine,
        String memberEmail,
        String memberName,
        Long bookId,
        String bookTitle) {
}
