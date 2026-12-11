package ro.mycode.onlinelibrary.loans;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.mysql.MySQLContainer;

class LoansMigrationIT {

    private static MySQLContainer mysql;

    @BeforeAll
    static void migrateEmptyDatabaseToV3() {
        mysql = new MySQLContainer("mysql:8.4");
        mysql.start();
        Flyway.configure()
                .dataSource(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword())
                .target("3")
                .load()
                .migrate();
    }

    @AfterAll
    static void stopDatabase() {
        mysql.stop();
    }

    @Test
    void loansTableHasTheColumnsOfTheDatabaseStructure() throws SQLException {
        // Act
        String columns = query("""
                SELECT GROUP_CONCAT(CONCAT(column_name, ':', column_type, ':', is_nullable) ORDER BY ordinal_position)
                FROM information_schema.columns WHERE table_schema = 'test' AND table_name = 'loans'
                """);

        // Assert
        assertThat(columns).isEqualTo(String.join(",",
                "id:bigint:NO", "member_id:varchar(36):NO", "member_email:varchar(160):NO",
                "member_name:varchar(120):NO", "book_id:bigint:NO", "borrowed_at:date:NO", "due_date:date:NO",
                "returned_at:date:YES", "renewed:tinyint(1):NO", "fine:decimal(10,2):NO"));
    }

    @Test
    void renewedAndFineDefaultToFalseAndZeroAndReturnedAtToNull() throws SQLException {
        // Arrange
        execute("INSERT INTO books (isbn, title, published_year, total_copies, created_at) "
                + "VALUES ('9780000000001', 'Defaults', 2000, 1, NOW(6))");

        // Act
        execute("INSERT INTO loans (member_id, member_email, member_name, book_id, borrowed_at, due_date) "
                + "SELECT 'sub-1', 'a@b.test', 'A B', id, '2026-01-15', '2026-01-29' FROM books "
                + "WHERE isbn = '9780000000001'");

        // Assert
        assertThat(query("SELECT CONCAT(renewed, ':', fine, ':', IFNULL(returned_at, 'null')) FROM loans "
                + "WHERE member_id = 'sub-1'")).isEqualTo("0:0.00:null");
    }

    @Test
    void aLoanCannotPointToAMissingBook() {
        // Act + Assert
        assertThatThrownBy(() -> execute("INSERT INTO loans (member_id, member_email, member_name, book_id, "
                + "borrowed_at, due_date) VALUES ('sub-2', 'a@b.test', 'A B', 999999, '2026-01-15', '2026-01-29')"))
                .isInstanceOf(SQLException.class)
                .hasMessageContaining("fk_loans_book");
    }

    private static String query(String sql) throws SQLException {
        try (Connection connection = connection(); Statement statement = connection.createStatement();
                ResultSet result = statement.executeQuery(sql)) {
            result.next();
            return result.getString(1);
        }
    }

    private static void execute(String sql) throws SQLException {
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }

    private static Connection connection() throws SQLException {
        return DriverManager.getConnection(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword());
    }
}
