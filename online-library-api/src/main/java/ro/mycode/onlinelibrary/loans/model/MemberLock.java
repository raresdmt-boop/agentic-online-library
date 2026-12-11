package ro.mycode.onlinelibrary.loans.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Lock-only row for a member; it carries no data. */
@Entity
@Table(name = "member_locks")
@Getter
@NoArgsConstructor
public class MemberLock {

    @Id
    @Column(name = "member_id", nullable = false, length = 36)
    private String memberId;
}
