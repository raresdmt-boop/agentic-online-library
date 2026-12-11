package ro.mycode.onlinelibrary.loans.repository;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ro.mycode.onlinelibrary.loans.model.Loan;

public interface LoanRepository extends JpaRepository<Loan, Long>, JpaSpecificationExecutor<Loan> {

    @Override
    @EntityGraph(attributePaths = "book")
    Page<Loan> findAll(Specification<Loan> specification, Pageable pageable);

    long countByBookIdAndReturnedAtIsNull(Long bookId);

    boolean existsByBookId(Long bookId);

    List<Loan> findByMemberIdAndReturnedAtIsNull(String memberId);

    @EntityGraph(attributePaths = "book")
    List<Loan> findByMemberIdOrderByBorrowedAtDescIdDesc(String memberId);

    @EntityGraph(attributePaths = "book")
    Optional<Loan> findByIdAndMemberId(Long id, String memberId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from Loan l where l.id = :id and l.memberId = :memberId")
    Optional<Loan> findByIdAndMemberIdForUpdate(@Param("id") Long id, @Param("memberId") String memberId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from Loan l where l.id = :id")
    Optional<Loan> findByIdForUpdate(@Param("id") Long id);

    @Query("""
            select new ro.mycode.onlinelibrary.loans.repository.BookLoanCount(l.book.id, count(l))
            from Loan l
            where l.book.id in :bookIds and l.returnedAt is null
            group by l.book.id
            """)
    List<BookLoanCount> countNotReturnedByBookIds(@Param("bookIds") Collection<Long> bookIds);
}
