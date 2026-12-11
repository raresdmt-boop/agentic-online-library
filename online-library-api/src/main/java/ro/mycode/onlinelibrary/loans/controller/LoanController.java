package ro.mycode.onlinelibrary.loans.controller;

import jakarta.validation.Valid;
import java.net.URI;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ro.mycode.onlinelibrary.loans.dto.LoanRequest;
import ro.mycode.onlinelibrary.loans.dto.LoanResponse;
import ro.mycode.onlinelibrary.loans.service.LoanCommandService;
import ro.mycode.onlinelibrary.users.model.CurrentUser;

@RestController
@RequestMapping("/api/loans")
@RequiredArgsConstructor
public class LoanController {

    private final LoanCommandService loanCommandService;

    @PostMapping
    @PreAuthorize("hasAuthority('LOAN_CREATE')")
    public ResponseEntity<LoanResponse> borrow(@Valid @RequestBody LoanRequest request,
            JwtAuthenticationToken authentication) {
        LoanResponse created = loanCommandService.borrow(CurrentUser.from(authentication.getToken()),
                request.bookId());
        return ResponseEntity.created(URI.create("/api/loans/" + created.id())).body(created);
    }
}
