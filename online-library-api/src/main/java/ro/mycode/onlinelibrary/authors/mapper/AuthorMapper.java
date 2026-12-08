package ro.mycode.onlinelibrary.authors.mapper;

import ro.mycode.onlinelibrary.authors.dto.AuthorRequest;
import ro.mycode.onlinelibrary.authors.dto.AuthorResponse;
import ro.mycode.onlinelibrary.authors.model.Author;

public final class AuthorMapper {

    private AuthorMapper() {
    }

    public static Author toEntity(AuthorRequest request) {
        return Author.builder()
                .fullName(request.fullName())
                .build();
    }

    public static void copyToEntity(AuthorRequest request, Author author) {
        author.setFullName(request.fullName());
    }

    public static AuthorResponse toResponse(Author author) {
        return new AuthorResponse(author.getId(), author.getFullName());
    }
}
