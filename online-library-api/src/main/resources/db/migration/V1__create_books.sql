CREATE TABLE books (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    isbn           CHAR(13)     NOT NULL,
    title          VARCHAR(200) NOT NULL,
    published_year SMALLINT     NOT NULL,
    total_copies   INT          NOT NULL,
    created_at     DATETIME(6)  NOT NULL,
    h5_probe       VARCHAR(20),
    CONSTRAINT pk_books PRIMARY KEY (id),
    CONSTRAINT uk_books_isbn UNIQUE (isbn)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
