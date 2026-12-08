package ro.mycode.onlinelibrary.books.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;

public record BookSearchRequest(
        Long authorId,
        String search,
        @Min(0) @Max(Integer.MAX_VALUE / BookSearchRequest.MAX_SIZE) Integer page,
        @Min(1) @Max(BookSearchRequest.MAX_SIZE) Integer size,
        @Pattern(regexp = "title|publishedYear|createdAt",
                message = "must be one of: title, publishedYear, createdAt") String sort,
        @Pattern(regexp = "asc|desc", message = "must be one of: asc, desc") String direction) {

    public static final int MAX_SIZE = 50;

    public BookSearchRequest {
        page = page == null ? 0 : page;
        size = size == null ? 12 : size;
        sort = sort == null ? "title" : sort;
        direction = direction == null ? "asc" : direction;
    }
}
