package ro.mycode.onlinelibrary.loans.exceptions;

import ro.mycode.onlinelibrary.system.exceptions.ConflictException;

public class LoanAlreadyReturnedException extends ConflictException {

    public LoanAlreadyReturnedException(Long id) {
        super("Loan " + id + " was already returned");
    }
}
