package ro.mycode.onlinelibrary.books.mapper;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import ro.mycode.onlinelibrary.authors.mapper.AuthorMapper;
import ro.mycode.onlinelibrary.authors.model.Author;
import ro.mycode.onlinelibrary.books.dto.BookRequest;
import ro.mycode.onlinelibrary.books.dto.BookResponse;
import ro.mycode.onlinelibrary.books.model.Book;

public final class BookMapper {

    private BookMapper() {
    }

    public static Book toEntity(BookRequest request, List<Author> authors, Instant createdAt) {
        return Book.builder()
                .isbn(request.isbn())
                .title(request.title())
                .publishedYear(request.publishedYear())
                .totalCopies(request.totalCopies())
                .createdAt(createdAt)
                .authors(new LinkedHashSet<>(authors))
                .build();
    }

    public static void copyToEntity(BookRequest request, List<Author> authors, Book book) {
        book.setIsbn(request.isbn());
        book.setTitle(request.title());
        book.setPublishedYear(request.publishedYear());
        book.setTotalCopies(request.totalCopies());
        book.setAuthors(new LinkedHashSet<>(authors));
    }

    public static BookResponse toResponse(Book book, long notReturned) {
        return new BookResponse(
                book.getId(),
                book.getIsbn(),
                book.getTitle(),
                book.getPublishedYear(),
                book.getTotalCopies(),
                book.getTotalCopies() - (int) notReturned,
                book.getCreatedAt(),
                book.getAuthors().stream().map(AuthorMapper::toResponse).toList());
    }
}
