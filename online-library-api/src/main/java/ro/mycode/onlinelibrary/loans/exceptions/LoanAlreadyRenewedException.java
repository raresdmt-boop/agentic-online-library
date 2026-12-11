package ro.mycode.onlinelibrary.loans.exceptions;

import ro.mycode.onlinelibrary.system.exceptions.ConflictException;

public class LoanAlreadyRenewedException extends ConflictException {

    public LoanAlreadyRenewedException(Long id) {
        super("Loan " + id + " was already renewed once");
    }
}
