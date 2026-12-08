package ro.mycode.onlinelibrary.books.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.hibernate.validator.constraints.UniqueElements;
import ro.mycode.onlinelibrary.books.validation.PublishedYear;

public record BookRequest(
        @NotNull @Pattern(regexp = "[0-9]{13}", message = "must have exactly 13 digits") String isbn,
        @NotBlank @Size(max = 200) String title,
        @NotNull @PublishedYear Integer publishedYear,
        @NotNull @Min(1) Integer totalCopies,
        @NotEmpty @UniqueElements List<@NotNull Long> authorIds) {
}
