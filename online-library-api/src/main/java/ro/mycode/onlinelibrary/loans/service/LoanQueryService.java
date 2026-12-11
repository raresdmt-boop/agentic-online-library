package ro.mycode.onlinelibrary.loans.service;

import java.util.List;
import ro.mycode.onlinelibrary.loans.dto.LoanResponse;
import ro.mycode.onlinelibrary.loans.dto.LoanSearchRequest;
import ro.mycode.onlinelibrary.system.PageResponse;
import ro.mycode.onlinelibrary.users.model.CurrentUser;

public interface LoanQueryService {

    List<LoanResponse> listMine(CurrentUser member);

    LoanResponse getMine(CurrentUser member, Long id);

    PageResponse<LoanResponse> search(LoanSearchRequest request);
}
