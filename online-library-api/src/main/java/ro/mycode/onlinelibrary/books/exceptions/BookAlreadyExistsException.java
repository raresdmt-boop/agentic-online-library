package ro.mycode.onlinelibrary.books.exceptions;

import ro.mycode.onlinelibrary.system.exceptions.ConflictException;

public class BookAlreadyExistsException extends ConflictException {

    public BookAlreadyExistsException(String isbn) {
        super("Book with ISBN '" + isbn + "' already exists");
    }
}
