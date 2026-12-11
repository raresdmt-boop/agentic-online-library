package ro.mycode.onlinelibrary.loans.exceptions;

import ro.mycode.onlinelibrary.system.exceptions.ConflictException;

public class BookNotAvailableException extends ConflictException {

    public BookNotAvailableException(String title) {
        super("Book '" + title + "' has no copy available");
    }
}
