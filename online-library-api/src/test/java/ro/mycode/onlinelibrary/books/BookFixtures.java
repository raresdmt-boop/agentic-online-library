package ro.mycode.onlinelibrary.books;

import java.util.LinkedHashSet;
import java.util.List;
import ro.mycode.onlinelibrary.authors.AuthorFixtures;
import ro.mycode.onlinelibrary.books.dto.BookRequest;
import ro.mycode.onlinelibrary.books.dto.BookResponse;
import ro.mycode.onlinelibrary.books.model.Book;
import ro.mycode.onlinelibrary.support.FixedClockConfiguration;

public final class BookFixtures {

    public static final String ION_ISBN = "9789734612345";
    public static final String MARA_ISBN = "9789734698765";

    private BookFixtures() {
    }

    public static BookRequest ionRequest() {
        return new BookRequest(ION_ISBN, "Ion", 1920, 3, List.of(1L));
    }

    public static Book ion(Long id) {
        return book(id, ION_ISBN, "Ion", 1920, 3);
    }

    public static Book mara(Long id) {
        return book(id, MARA_ISBN, "Mara", 1906, 2);
    }

    public static BookResponse ionResponse(Long id) {
        return new BookResponse(id, ION_ISBN, "Ion", 1920, 3, 3, FixedClockConfiguration.NOW,
                List.of(AuthorFixtures.rebreanuResponse(1L)));
    }

    private static Book book(Long id, String isbn, String title, int publishedYear, int totalCopies) {
        return Book.builder()
                .id(id)
                .isbn(isbn)
                .title(title)
                .publishedYear(publishedYear)
                .totalCopies(totalCopies)
                .createdAt(FixedClockConfiguration.NOW)
                .authors(new LinkedHashSet<>(List.of(AuthorFixtures.rebreanu(1L))))
                .build();
    }
}
