package ro.mycode.onlinelibrary.authors;

import ro.mycode.onlinelibrary.authors.dto.AuthorRequest;
import ro.mycode.onlinelibrary.authors.dto.AuthorResponse;
import ro.mycode.onlinelibrary.authors.model.Author;

public final class AuthorFixtures {

    public static final String REBREANU = "Liviu Rebreanu";
    public static final String SLAVICI = "Ioan Slavici";

    private AuthorFixtures() {
    }

    public static AuthorRequest rebreanuRequest() {
        return new AuthorRequest(REBREANU);
    }

    public static Author rebreanu(Long id) {
        return Author.builder().id(id).fullName(REBREANU).build();
    }

    public static Author slavici(Long id) {
        return Author.builder().id(id).fullName(SLAVICI).build();
    }

    public static AuthorResponse rebreanuResponse(Long id) {
        return new AuthorResponse(id, REBREANU);
    }
}
