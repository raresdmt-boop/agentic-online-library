package ro.mycode.onlinelibrary.authors.exceptions;

import ro.mycode.onlinelibrary.system.exceptions.NotFoundException;

public class AuthorNotFoundException extends NotFoundException {

    public AuthorNotFoundException(Long id) {
        super("Author with id " + id + " was not found");
    }
}
