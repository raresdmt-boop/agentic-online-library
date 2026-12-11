package ro.mycode.onlinelibrary.loans.exceptions;

import ro.mycode.onlinelibrary.system.exceptions.ConflictException;

public class LoanLimitReachedException extends ConflictException {

    public LoanLimitReachedException(int limit) {
        super("You already have " + limit + " loans not returned");
    }
}
