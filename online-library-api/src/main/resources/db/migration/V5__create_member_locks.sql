-- One row per member, used only as a lock: borrow locks it before the book row so that
-- two requests of the same member cannot both pass the 3-loan limit check.
CREATE TABLE member_locks (
    member_id VARCHAR(36) NOT NULL,
    CONSTRAINT pk_member_locks PRIMARY KEY (member_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
