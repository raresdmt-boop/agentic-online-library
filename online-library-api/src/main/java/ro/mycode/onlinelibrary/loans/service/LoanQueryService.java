package ro.mycode.onlinelibrary.loans.service;

import java.util.List;
import ro.mycode.onlinelibrary.loans.dto.LoanResponse;
import ro.mycode.onlinelibrary.users.model.CurrentUser;

public interface LoanQueryService {

    List<LoanResponse> listMine(CurrentUser member);

    LoanResponse getMine(CurrentUser member, Long id);
}
