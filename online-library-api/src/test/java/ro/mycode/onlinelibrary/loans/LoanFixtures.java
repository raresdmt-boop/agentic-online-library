package ro.mycode.onlinelibrary.loans;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import ro.mycode.onlinelibrary.books.BookFixtures;
import ro.mycode.onlinelibrary.books.model.Book;
import ro.mycode.onlinelibrary.loans.dto.LoanResponse;
import ro.mycode.onlinelibrary.loans.model.Loan;
import ro.mycode.onlinelibrary.loans.model.LoanStatus;
import ro.mycode.onlinelibrary.support.JwtFixtures;
import ro.mycode.onlinelibrary.users.model.CurrentUser;

public final class LoanFixtures {

    public static final LocalDate TODAY = LocalDate.of(2026, 1, 15);
    public static final String MEMBER_ID = "member-sub";
    public static final String OTHER_MEMBER_ID = "other-member-sub";

    private LoanFixtures() {
    }

    public static CurrentUser member() {
        return new CurrentUser(MEMBER_ID, "member@library.test", "Member One");
    }

    public static CurrentUser otherMember() {
        return new CurrentUser(OTHER_MEMBER_ID, "member2@library.test", "Member Two");
    }

    public static JwtAuthenticationToken memberAuthentication() {
        return new JwtAuthenticationToken(JwtFixtures.jwt(MEMBER_ID, "member@library.test", "Member One",
                List.of("MEMBER")));
    }

    public static Loan loan(Long id, Book book, LocalDate borrowedAt, LocalDate dueDate) {
        return Loan.builder()
                .id(id)
                .memberId(MEMBER_ID)
                .memberEmail("member@library.test")
                .memberName("Member One")
                .book(book)
                .borrowedAt(borrowedAt)
                .dueDate(dueDate)
                .fine(BigDecimal.ZERO.setScale(2))
                .build();
    }

    public static Loan activeLoan(Long id, Book book) {
        return loan(id, book, TODAY, TODAY.plusDays(14));
    }

    public static Loan overdueLoan(Long id, Book book) {
        return loan(id, book, TODAY.minusDays(20), TODAY.minusDays(6));
    }

    public static Loan returnedLoan(Long id, Book book, LocalDate returnedAt, String fine) {
        Loan loan = loan(id, book, TODAY.minusDays(20), TODAY.minusDays(6));
        loan.setReturnedAt(returnedAt);
        loan.setFine(new BigDecimal(fine));
        return loan;
    }

    public static LoanResponse activeResponse(Long id, Long bookId) {
        return new LoanResponse(id, LoanStatus.ACTIVE, TODAY, TODAY.plusDays(14), null, false, 0,
                new BigDecimal("0.00"), "member@library.test", "Member One", bookId, "Ion");
    }

    public static Book ion() {
        return BookFixtures.ion(1L);
    }

    public static LoanResponse renewedResponse(Long id, Long bookId) {
        return new LoanResponse(id, LoanStatus.ACTIVE, TODAY, TODAY.plusDays(28), null, true, 0,
                new BigDecimal("0.00"), "member@library.test", "Member One", bookId, "Ion");
    }

    public static LoanResponse returnedResponse(Long id, Long bookId) {
        return new LoanResponse(id, LoanStatus.RETURNED, TODAY.minusDays(19), TODAY.minusDays(5), TODAY, false, 5,
                new BigDecimal("10.00"), "member@library.test", "Member One", bookId, "Ion");
    }
}
