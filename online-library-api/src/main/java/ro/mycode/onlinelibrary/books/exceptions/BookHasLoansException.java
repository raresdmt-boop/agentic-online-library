package ro.mycode.onlinelibrary.books.exceptions;

import ro.mycode.onlinelibrary.system.exceptions.ConflictException;

public class BookHasLoansException extends ConflictException {

    public BookHasLoansException(Long id) {
        super("Book with id " + id + " has loans and cannot be deleted");
    }
}
