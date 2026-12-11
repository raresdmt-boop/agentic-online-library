CREATE TABLE loans (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    member_id    VARCHAR(36)   NOT NULL,
    member_email VARCHAR(160)  NOT NULL,
    member_name  VARCHAR(120)  NOT NULL,
    book_id      BIGINT        NOT NULL,
    borrowed_at  DATE          NOT NULL,
    due_date     DATE          NOT NULL,
    returned_at  DATE          NULL,
    renewed      BOOLEAN       NOT NULL DEFAULT FALSE,
    fine         DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    CONSTRAINT pk_loans PRIMARY KEY (id),
    CONSTRAINT fk_loans_book FOREIGN KEY (book_id) REFERENCES books (id),
    INDEX idx_loans_book_returned (book_id, returned_at),
    INDEX idx_loans_member_returned (member_id, returned_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
