package ro.mycode.onlinelibrary.loans.service;

import ro.mycode.onlinelibrary.loans.dto.LoanResponse;
import ro.mycode.onlinelibrary.users.model.CurrentUser;

public interface LoanCommandService {

    LoanResponse borrow(CurrentUser member, Long bookId);

    LoanResponse renew(CurrentUser member, Long id);

    LoanResponse returnLoan(Long id);
}
