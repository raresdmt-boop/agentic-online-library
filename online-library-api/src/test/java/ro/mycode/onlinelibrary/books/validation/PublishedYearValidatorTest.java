package ro.mycode.onlinelibrary.books.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PublishedYearValidatorTest {

    private final PublishedYearValidator validator = new PublishedYearValidator(
            Clock.fixed(Instant.parse("2026-01-15T10:00:00Z"), ZoneOffset.UTC));

    @ParameterizedTest
    @CsvSource({"1449, false", "1450, true", "2026, true", "2027, false"})
    void acceptsOnlyYearsFrom1450UpToTheClockYear(int year, boolean expected) {
        // Act
        boolean valid = validator.isValid(year, null);

        // Assert
        assertThat(valid).isEqualTo(expected);
    }
}
