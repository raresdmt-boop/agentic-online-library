package ro.mycode.onlinelibrary.loans;

import static org.assertj.core.api.Assertions.assertThat;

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

class MemberLocksMigrationIT {

    private static MySQLContainer mysql;

    @BeforeAll
    static void migrateEmptyDatabaseToV5() {
        mysql = new MySQLContainer("mysql:8.4");
        mysql.start();
        Flyway.configure()
                .dataSource(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword())
                .target("5")
                .load()
                .migrate();
    }

    @AfterAll
    static void stopDatabase() {
        mysql.stop();
    }

    @Test
    void memberLocksHasOnlyTheMemberIdPrimaryKeyWithTheSameTypeAsLoans() throws SQLException {
        // Act
        String columns = query("""
                SELECT GROUP_CONCAT(CONCAT(column_name, ':', column_type, ':', is_nullable, ':', column_key)
                ORDER BY ordinal_position)
                FROM information_schema.columns WHERE table_schema = 'test' AND table_name = 'member_locks'
                """);

        // Assert
        assertThat(columns).isEqualTo("member_id:varchar(36):NO:PRI");
    }

    @Test
    void theIdempotentInsertCreatesTheRowOnceAndKeepsItOnTheSecondCall() throws SQLException {
        // Act
        execute("INSERT INTO member_locks (member_id) VALUES ('sub-1') ON DUPLICATE KEY UPDATE member_id = member_id");
        execute("INSERT INTO member_locks (member_id) VALUES ('sub-1') ON DUPLICATE KEY UPDATE member_id = member_id");

        // Assert
        assertThat(query("SELECT COUNT(*) FROM member_locks WHERE member_id = 'sub-1'")).isEqualTo("1");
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
