package ro.mycode.onlinelibrary.loans.exceptions;

import ro.mycode.onlinelibrary.system.exceptions.NotFoundException;

public class LoanNotFoundException extends NotFoundException {

    public LoanNotFoundException(Long id) {
        super("Loan with id " + id + " was not found");
    }
}
