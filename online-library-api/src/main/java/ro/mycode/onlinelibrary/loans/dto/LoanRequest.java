package ro.mycode.onlinelibrary.loans.dto;

import jakarta.validation.constraints.NotNull;

public record LoanRequest(@NotNull Long bookId) {
}
