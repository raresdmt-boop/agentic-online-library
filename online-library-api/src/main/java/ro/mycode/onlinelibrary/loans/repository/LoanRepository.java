package ro.mycode.onlinelibrary.loans.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ro.mycode.onlinelibrary.loans.model.Loan;

public interface LoanRepository extends JpaRepository<Loan, Long> {
}
