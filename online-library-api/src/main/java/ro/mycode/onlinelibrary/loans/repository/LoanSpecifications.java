package ro.mycode.onlinelibrary.loans.repository;

import java.time.LocalDate;
import org.springframework.data.jpa.domain.Specification;
import ro.mycode.onlinelibrary.loans.model.Loan;
import ro.mycode.onlinelibrary.loans.model.LoanStatus;

public final class LoanSpecifications {

    private LoanSpecifications() {
    }

    public static Specification<Loan> hasStatus(LoanStatus status, LocalDate today) {
        return (root, query, builder) -> {
            if (status == null) {
                return null;
            }
            return switch (status) {
                case RETURNED -> builder.isNotNull(root.get("returnedAt"));
                case OVERDUE -> builder.and(
                        builder.isNull(root.get("returnedAt")),
                        builder.lessThan(root.<LocalDate>get("dueDate"), today));
                case ACTIVE -> builder.and(
                        builder.isNull(root.get("returnedAt")),
                        builder.greaterThanOrEqualTo(root.<LocalDate>get("dueDate"), today));
            };
        };
    }
}
