package ro.mycode.onlinelibrary.books.mapper;

import java.time.Instant;
import ro.mycode.onlinelibrary.books.dto.BookRequest;
import ro.mycode.onlinelibrary.books.dto.BookResponse;
import ro.mycode.onlinelibrary.books.model.Book;

public final class BookMapper {

    private BookMapper() {
    }

    public static Book toEntity(BookRequest request, Instant createdAt) {
        return Book.builder()
                .isbn(request.isbn())
                .title(request.title())
                .publishedYear(request.publishedYear())
                .totalCopies(request.totalCopies())
                .createdAt(createdAt)
                .build();
    }

    public static void copyToEntity(BookRequest request, Book book) {
        book.setIsbn(request.isbn());
        book.setTitle(request.title());
        book.setPublishedYear(request.publishedYear());
        book.setTotalCopies(request.totalCopies());
    }

    public static BookResponse toResponse(Book book) {
        return new BookResponse(
                book.getId(),
                book.getIsbn(),
                book.getTitle(),
                book.getPublishedYear(),
                book.getTotalCopies(),
                book.getTotalCopies(),
                book.getCreatedAt());
    }
}
