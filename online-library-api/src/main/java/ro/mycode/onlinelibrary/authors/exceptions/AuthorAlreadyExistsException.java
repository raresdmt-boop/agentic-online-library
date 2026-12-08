package ro.mycode.onlinelibrary.authors.exceptions;

import ro.mycode.onlinelibrary.system.exceptions.ConflictException;

public class AuthorAlreadyExistsException extends ConflictException {

    public AuthorAlreadyExistsException(String fullName) {
        super("Author with name '" + fullName + "' already exists");
    }
}
