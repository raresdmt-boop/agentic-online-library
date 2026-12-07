package ro.mycode.onlinelibrary.books.dto;

import java.time.Instant;

public record BookResponse(
        Long id,
        String isbn,
        String title,
        Integer publishedYear,
        Integer totalCopies,
        Integer availableCopies,
        Instant createdAt) {
}
