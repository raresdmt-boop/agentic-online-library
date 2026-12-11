package ro.mycode.onlinelibrary.loans.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ro.mycode.onlinelibrary.books.exceptions.BookNotFoundException;
import ro.mycode.onlinelibrary.books.model.Book;
import ro.mycode.onlinelibrary.books.repository.BookRepository;
import ro.mycode.onlinelibrary.loans.dto.LoanResponse;
import ro.mycode.onlinelibrary.loans.exceptions.LoanNotFoundException;
import ro.mycode.onlinelibrary.loans.mapper.LoanMapper;
import ro.mycode.onlinelibrary.loans.model.Loan;
import ro.mycode.onlinelibrary.loans.repository.LoanRepository;
import ro.mycode.onlinelibrary.loans.repository.MemberLockRepository;
import ro.mycode.onlinelibrary.loans.rules.LoanRules;
import ro.mycode.onlinelibrary.users.model.CurrentUser;

@Service
@RequiredArgsConstructor
@Transactional
public class LoanCommandServiceImpl implements LoanCommandService {

    private final LoanRepository loanRepository;
    private final BookRepository bookRepository;
    private final MemberLockRepository memberLockRepository;
    private final Clock clock;

    @Override
    public LoanResponse borrow(CurrentUser member, Long bookId) {
        // Fixed lock order: member, then book. The member lock serializes the 3-loan limit per member.
        // No plain read happens before both locks, so the REPEATABLE READ snapshot taken by the reads
        // below starts after the previous holder committed.
        memberLockRepository.ensureExists(member.id());
        memberLockRepository.findByMemberIdForUpdate(member.id());
        Book book = bookRepository.findByIdForUpdate(bookId)
                .orElseThrow(() -> new BookNotFoundException(bookId));
        LocalDate today = LocalDate.now(clock);
        List<Loan> memberLoansNotReturned = loanRepository.findByMemberIdAndReturnedAtIsNull(member.id());
        long bookLoansNotReturned = loanRepository.countByBookIdAndReturnedAtIsNull(bookId);
        LoanRules.checkCanBorrow(book, memberLoansNotReturned, bookLoansNotReturned, today);
        Loan saved = loanRepository.save(LoanMapper.toEntity(member, book, today));
        return LoanMapper.toResponse(saved, today);
    }

    @Override
    public LoanResponse renew(CurrentUser member, Long id) {
        Loan loan = loanRepository.findByIdAndMemberIdForUpdate(id, member.id())
                .orElseThrow(() -> new LoanNotFoundException(id));
        LocalDate today = LocalDate.now(clock);
        LoanRules.checkCanRenew(loan, today);
        loan.setDueDate(LoanRules.renewedDueDate(loan.getDueDate()));
        loan.setRenewed(true);
        return LoanMapper.toResponse(loanRepository.save(loan), today);
    }

    @Override
    public LoanResponse returnLoan(Long id) {
        Loan loan = loanRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new LoanNotFoundException(id));
        LoanRules.checkCanReturn(loan);
        LocalDate today = LocalDate.now(clock);
        loan.setReturnedAt(today);
        loan.setFine(LoanRules.fineFor(LoanRules.daysLate(loan, today)));
        return LoanMapper.toResponse(loanRepository.save(loan), today);
    }
}
