package ro.mycode.onlinelibrary.books.dto;

import java.time.Instant;
import java.util.List;
import ro.mycode.onlinelibrary.authors.dto.AuthorResponse;

public record BookResponse(
        Long id,
        String isbn,
        String title,
        Integer publishedYear,
        Integer totalCopies,
        Integer availableCopies,
        Instant createdAt,
        List<AuthorResponse> authors) {
}
