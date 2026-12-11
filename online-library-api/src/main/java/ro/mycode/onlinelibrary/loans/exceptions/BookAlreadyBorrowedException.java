package ro.mycode.onlinelibrary.loans.exceptions;

import ro.mycode.onlinelibrary.system.exceptions.ConflictException;

public class BookAlreadyBorrowedException extends ConflictException {

    public BookAlreadyBorrowedException(String title) {
        super("You have already borrowed the book '" + title + "' and have not returned it");
    }
}
