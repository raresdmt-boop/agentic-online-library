package ro.mycode.onlinelibrary.loans.exceptions;

import ro.mycode.onlinelibrary.system.exceptions.ConflictException;

public class MemberHasOverdueLoanException extends ConflictException {

    public MemberHasOverdueLoanException() {
        super("You have an overdue loan and cannot borrow another book");
    }
}
