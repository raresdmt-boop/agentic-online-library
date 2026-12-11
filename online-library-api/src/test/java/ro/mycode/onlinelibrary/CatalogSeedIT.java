package ro.mycode.onlinelibrary;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.mysql.MySQLContainer;

class CatalogSeedIT {

    private MySQLContainer mysql;

    @BeforeEach
    void startDatabase() {
        mysql = new MySQLContainer("mysql:8.4");
        mysql.start();
    }

    @AfterEach
    void stopDatabase() {
        mysql.stop();
    }

    @Test
    void emptyDatabaseGetsSixAuthorsAndFifteenBooksAllWithAuthors() throws SQLException {
        // Act
        migrate("latest");

        // Assert
        assertThat(count("authors")).isEqualTo(6);
        assertThat(count("books")).isEqualTo(15);
        assertThat(query("SELECT COUNT(*) FROM books b WHERE NOT EXISTS "
                + "(SELECT 1 FROM book_authors ba WHERE ba.book_id = b.id)")).isZero();
        assertThat(query("SELECT COUNT(*) FROM (SELECT book_id FROM book_authors GROUP BY book_id "
                + "HAVING COUNT(*) = 2) two_authors")).isGreaterThanOrEqualTo(2);
        assertThat(query("SELECT COUNT(*) FROM flyway_schema_history WHERE success = 1")).isEqualTo(4);
    }

    @Test
    void databaseWithOwnBooksAndAuthorsKeepsThemAndGetsTheMissingSeedRows() throws SQLException {
        // Arrange
        migrate("3");
        execute("INSERT INTO authors (full_name) VALUES ('Liviu Rebreanu'), ('Autor Propriu')");
        execute("INSERT INTO books (isbn, title, published_year, total_copies, created_at) VALUES "
                + "('9789734690011', 'Ion, editia mea', 1921, 9, NOW(6)), "
                + "('9780000000009', 'Cartea mea', 2020, 1, NOW(6))");
        execute("INSERT INTO book_authors (book_id, author_id) SELECT b.id, a.id FROM books b, authors a "
                + "WHERE b.isbn = '9789734690011' AND a.full_name = 'Liviu Rebreanu'");
        execute("INSERT INTO book_authors (book_id, author_id) SELECT b.id, a.id FROM books b, authors a "
                + "WHERE b.isbn = '9780000000009' AND a.full_name = 'Autor Propriu'");

        // Act
        migrate("latest");

        // Assert
        assertThat(count("authors")).isEqualTo(7);
        assertThat(count("books")).isEqualTo(16);
        assertThat(query("SELECT COUNT(*) FROM books WHERE isbn = '9789734690011' AND title = 'Ion, editia mea' "
                + "AND total_copies = 9")).isEqualTo(1);
        assertThat(query("SELECT COUNT(*) FROM book_authors ba JOIN books b ON b.id = ba.book_id "
                + "WHERE b.isbn = '9789734690011'")).isEqualTo(1);
        assertThat(query("SELECT COUNT(*) FROM book_authors ba JOIN books b ON b.id = ba.book_id "
                + "WHERE b.isbn = '9780000000009'")).isEqualTo(1);
        assertThat(query("SELECT COUNT(*) FROM books b WHERE NOT EXISTS "
                + "(SELECT 1 FROM book_authors ba WHERE ba.book_id = b.id)")).isZero();
        assertThat(query("SELECT COUNT(*) FROM flyway_schema_history WHERE success = 1")).isEqualTo(4);
    }

    private void migrate(String target) {
        Flyway.configure()
                .dataSource(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword())
                .target(target)
                .load()
                .migrate();
    }

    private int count(String table) throws SQLException {
        return query("SELECT COUNT(*) FROM " + table);
    }

    private int query(String sql) throws SQLException {
        try (Connection connection = connection(); Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery(sql)) {
            result.next();
            return result.getInt(1);
        }
    }

    private void execute(String sql) throws SQLException {
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }

    private Connection connection() throws SQLException {
        return DriverManager.getConnection(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword());
    }
}
