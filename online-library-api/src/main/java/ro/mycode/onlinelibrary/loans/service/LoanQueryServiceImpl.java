package ro.mycode.onlinelibrary.loans.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ro.mycode.onlinelibrary.loans.dto.LoanResponse;
import ro.mycode.onlinelibrary.loans.dto.LoanSearchRequest;
import ro.mycode.onlinelibrary.loans.exceptions.LoanNotFoundException;
import ro.mycode.onlinelibrary.loans.mapper.LoanMapper;
import ro.mycode.onlinelibrary.loans.model.Loan;
import ro.mycode.onlinelibrary.loans.repository.LoanRepository;
import ro.mycode.onlinelibrary.loans.repository.LoanSpecifications;
import ro.mycode.onlinelibrary.system.PageResponse;
import ro.mycode.onlinelibrary.users.model.CurrentUser;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LoanQueryServiceImpl implements LoanQueryService {

    private final LoanRepository loanRepository;
    private final Clock clock;

    @Override
    public List<LoanResponse> listMine(CurrentUser member) {
        LocalDate today = LocalDate.now(clock);
        return loanRepository.findByMemberIdOrderByBorrowedAtDescIdDesc(member.id()).stream()
                .map(loan -> LoanMapper.toResponse(loan, today))
                .toList();
    }

    @Override
    public LoanResponse getMine(CurrentUser member, Long id) {
        return loanRepository.findByIdAndMemberId(id, member.id())
                .map(loan -> LoanMapper.toResponse(loan, LocalDate.now(clock)))
                .orElseThrow(() -> new LoanNotFoundException(id));
    }

    @Override
    public PageResponse<LoanResponse> search(LoanSearchRequest request) {
        LocalDate today = LocalDate.now(clock);
        Specification<Loan> specification = Specification.where(LoanSpecifications.hasStatus(request.status(), today));
        Sort sort = Sort.by(Sort.Direction.DESC, "borrowedAt").and(Sort.by(Sort.Direction.DESC, "id"));
        Pageable pageable = PageRequest.of(request.page(), request.size(), sort);
        return PageResponse.from(loanRepository.findAll(specification, pageable)
                .map(loan -> LoanMapper.toResponse(loan, today)));
    }
}
