package ro.mycode.onlinelibrary.books.repository;

import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;
import ro.mycode.onlinelibrary.books.model.Book;

public final class BookSpecifications {

    private BookSpecifications() {
    }

    public static Specification<Book> hasAuthor(Long authorId) {
        return (root, query, builder) -> authorId == null
                ? null
                : builder.equal(root.join("authors").get("id"), authorId);
    }

    public static Specification<Book> titleContains(String search) {
        return (root, query, builder) -> search == null || search.isBlank()
                ? null
                : builder.like(builder.lower(root.get("title")), containsPattern(search), '\\');
    }

    private static String containsPattern(String search) {
        String literal = search.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + literal + "%";
    }
}
