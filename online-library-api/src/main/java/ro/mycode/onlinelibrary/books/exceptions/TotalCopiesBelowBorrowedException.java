package ro.mycode.onlinelibrary.books.exceptions;

import ro.mycode.onlinelibrary.system.exceptions.ConflictException;

public class TotalCopiesBelowBorrowedException extends ConflictException {

    public TotalCopiesBelowBorrowedException(int totalCopies, long borrowed) {
        super("Total copies " + totalCopies + " is below the " + borrowed + " copies not returned");
    }
}
