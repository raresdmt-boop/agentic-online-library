package ro.mycode.onlinelibrary.books.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ro.mycode.onlinelibrary.authors.exceptions.AuthorNotFoundException;
import ro.mycode.onlinelibrary.authors.model.Author;
import ro.mycode.onlinelibrary.authors.repository.AuthorRepository;
import ro.mycode.onlinelibrary.books.dto.BookRequest;
import ro.mycode.onlinelibrary.books.dto.BookResponse;
import ro.mycode.onlinelibrary.books.exceptions.BookAlreadyExistsException;
import ro.mycode.onlinelibrary.books.exceptions.BookHasLoansException;
import ro.mycode.onlinelibrary.books.exceptions.BookNotFoundException;
import ro.mycode.onlinelibrary.books.exceptions.TotalCopiesBelowBorrowedException;
import ro.mycode.onlinelibrary.books.mapper.BookMapper;
import ro.mycode.onlinelibrary.books.model.Book;
import ro.mycode.onlinelibrary.books.repository.BookRepository;
import ro.mycode.onlinelibrary.loans.repository.LoanRepository;

@Service
@RequiredArgsConstructor
@Transactional
public class BookCommandServiceImpl implements BookCommandService {

    private final BookRepository bookRepository;
    private final AuthorRepository authorRepository;
    private final LoanRepository loanRepository;
    private final Clock clock;

    @Override
    public BookResponse create(BookRequest request) {
        List<Author> authors = findAuthors(request.authorIds());
        if (bookRepository.existsByIsbn(request.isbn())) {
            throw new BookAlreadyExistsException(request.isbn());
        }
        Instant createdAt = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        Book saved = bookRepository.save(BookMapper.toEntity(request, authors, createdAt));
        return BookMapper.toResponse(saved, 0);
    }

    @Override
    public BookResponse update(Long id, BookRequest request) {
        Book book = bookRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new BookNotFoundException(id));
        List<Author> authors = findAuthors(request.authorIds());
        if (bookRepository.existsByIsbnAndIdNot(request.isbn(), id)) {
            throw new BookAlreadyExistsException(request.isbn());
        }
        long notReturned = loanRepository.countByBookIdAndReturnedAtIsNull(id);
        if (request.totalCopies() < notReturned) {
            throw new TotalCopiesBelowBorrowedException(request.totalCopies(), notReturned);
        }
        BookMapper.copyToEntity(request, authors, book);
        return BookMapper.toResponse(bookRepository.save(book), notReturned);
    }

    @Override
    public void delete(Long id) {
        Book book = bookRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new BookNotFoundException(id));
        if (loanRepository.existsByBookId(id)) {
            throw new BookHasLoansException(id);
        }
        bookRepository.delete(book);
    }

    private List<Author> findAuthors(List<Long> ids) {
        List<Author> authors = authorRepository.findAllByIdInOrderByFullNameAsc(ids);
        List<Long> foundIds = authors.stream().map(Author::getId).toList();
        ids.stream()
                .filter(id -> !foundIds.contains(id))
                .findFirst()
                .ifPresent(id -> {
                    throw new AuthorNotFoundException(id);
                });
        return authors;
    }
}
