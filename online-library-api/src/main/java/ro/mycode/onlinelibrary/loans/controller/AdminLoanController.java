package ro.mycode.onlinelibrary.loans.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ro.mycode.onlinelibrary.loans.dto.LoanResponse;
import ro.mycode.onlinelibrary.loans.dto.LoanSearchRequest;
import ro.mycode.onlinelibrary.loans.service.LoanCommandService;
import ro.mycode.onlinelibrary.loans.service.LoanQueryService;
import ro.mycode.onlinelibrary.system.PageResponse;

@RestController
@RequestMapping("/api/admin/loans")
@RequiredArgsConstructor
public class AdminLoanController {

    private final LoanQueryService loanQueryService;
    private final LoanCommandService loanCommandService;

    @GetMapping
    @PreAuthorize("hasAuthority('LOAN_READ_ALL')")
    public PageResponse<LoanResponse> search(@Valid LoanSearchRequest request) {
        return loanQueryService.search(request);
    }

    @PatchMapping("/{id}/return")
    @PreAuthorize("hasAuthority('LOAN_MANAGE')")
    public LoanResponse returnLoan(@PathVariable Long id) {
        return loanCommandService.returnLoan(id);
    }
}
