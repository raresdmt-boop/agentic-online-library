package ro.mycode.onlinelibrary.loans.repository;

public record BookLoanCount(Long bookId, long notReturned) {
}
