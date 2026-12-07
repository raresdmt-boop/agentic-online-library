package ro.mycode.onlinelibrary.books.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.time.Clock;
import java.time.Year;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class PublishedYearValidator implements ConstraintValidator<PublishedYear, Integer> {

    private static final int FIRST_YEAR = 1450;

    private final Clock clock;

    @Override
    public boolean isValid(Integer year, ConstraintValidatorContext context) {
        return year == null || (year >= FIRST_YEAR && year <= Year.now(clock).getValue());
    }
}
