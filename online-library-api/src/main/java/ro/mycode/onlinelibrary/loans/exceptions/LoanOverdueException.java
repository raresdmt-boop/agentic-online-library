package ro.mycode.onlinelibrary.loans.exceptions;

import ro.mycode.onlinelibrary.system.exceptions.ConflictException;

public class LoanOverdueException extends ConflictException {

    public LoanOverdueException(Long id) {
        super("Loan " + id + " is overdue and cannot be renewed");
    }
}
