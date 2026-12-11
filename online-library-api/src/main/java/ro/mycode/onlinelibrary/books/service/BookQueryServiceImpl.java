package ro.mycode.onlinelibrary.books.service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ro.mycode.onlinelibrary.books.dto.BookResponse;
import ro.mycode.onlinelibrary.books.dto.BookSearchRequest;
import ro.mycode.onlinelibrary.books.exceptions.BookNotFoundException;
import ro.mycode.onlinelibrary.books.mapper.BookMapper;
import ro.mycode.onlinelibrary.books.model.Book;
import ro.mycode.onlinelibrary.books.repository.BookRepository;
import ro.mycode.onlinelibrary.books.repository.BookSpecifications;
import ro.mycode.onlinelibrary.loans.repository.BookLoanCount;
import ro.mycode.onlinelibrary.loans.repository.LoanRepository;
import ro.mycode.onlinelibrary.system.PageResponse;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BookQueryServiceImpl implements BookQueryService {

    private final BookRepository bookRepository;
    private final LoanRepository loanRepository;

    @Override
    public PageResponse<BookResponse> search(BookSearchRequest request) {
        Specification<Book> specification = Specification
                .where(BookSpecifications.hasAuthor(request.authorId()))
                .and(BookSpecifications.titleContains(request.search()));
        Sort sort = Sort.by(Sort.Direction.fromString(request.direction()), request.sort())
                .and(Sort.by(Sort.Direction.ASC, "id"));
        Pageable pageable = PageRequest.of(request.page(), request.size(), sort);
        Page<Book> books = bookRepository.findAll(specification, pageable);
        Map<Long, Long> notReturned = notReturnedByBook(books.getContent());
        return PageResponse.from(books.map(book ->
                BookMapper.toResponse(book, notReturned.getOrDefault(book.getId(), 0L))));
    }

    @Override
    public BookResponse findById(Long id) {
        Book book = bookRepository.findById(id)
                .orElseThrow(() -> new BookNotFoundException(id));
        return BookMapper.toResponse(book, loanRepository.countByBookIdAndReturnedAtIsNull(id));
    }

    private Map<Long, Long> notReturnedByBook(List<Book> books) {
        if (books.isEmpty()) {
            return Map.of();
        }
        return loanRepository.countNotReturnedByBookIds(books.stream().map(Book::getId).toList()).stream()
                .collect(Collectors.toMap(BookLoanCount::bookId, BookLoanCount::notReturned));
    }
}
