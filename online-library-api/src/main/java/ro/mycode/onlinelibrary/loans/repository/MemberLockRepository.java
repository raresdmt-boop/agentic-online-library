package ro.mycode.onlinelibrary.loans.repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ro.mycode.onlinelibrary.loans.model.MemberLock;

public interface MemberLockRepository extends JpaRepository<MemberLock, String> {

    /** Idempotent insert; takes the row lock even when the row already exists. */
    @Modifying
    @Query(value = "INSERT INTO member_locks (member_id) VALUES (:memberId) "
            + "ON DUPLICATE KEY UPDATE member_id = member_id", nativeQuery = true)
    void ensureExists(@Param("memberId") String memberId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from MemberLock m where m.memberId = :memberId")
    Optional<MemberLock> findByMemberIdForUpdate(@Param("memberId") String memberId);
}
