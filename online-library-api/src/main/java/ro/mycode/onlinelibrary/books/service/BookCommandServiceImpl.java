package ro.mycode.onlinelibrary.books.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ro.mycode.onlinelibrary.books.dto.BookRequest;
import ro.mycode.onlinelibrary.books.dto.BookResponse;
import ro.mycode.onlinelibrary.books.exceptions.BookAlreadyExistsException;
import ro.mycode.onlinelibrary.books.exceptions.BookNotFoundException;
import ro.mycode.onlinelibrary.books.mapper.BookMapper;
import ro.mycode.onlinelibrary.books.model.Book;
import ro.mycode.onlinelibrary.books.repository.BookRepository;

@Service
@RequiredArgsConstructor
@Transactional
public class BookCommandServiceImpl implements BookCommandService {

    private final BookRepository bookRepository;
    private final Clock clock;

    @Override
    public BookResponse create(BookRequest request) {
        if (bookRepository.existsByIsbn(request.isbn())) {
            throw new BookAlreadyExistsException(request.isbn());
        }
        Instant createdAt = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        Book saved = bookRepository.save(BookMapper.toEntity(request, createdAt));
        return BookMapper.toResponse(saved);
    }

    @Override
    public BookResponse update(Long id, BookRequest request) {
        Book book = bookRepository.findById(id)
                .orElseThrow(() -> new BookNotFoundException(id));
        if (bookRepository.existsByIsbnAndIdNot(request.isbn(), id)) {
            throw new BookAlreadyExistsException(request.isbn());
        }
        BookMapper.copyToEntity(request, book);
        return BookMapper.toResponse(bookRepository.save(book));
    }

    @Override
    public void delete(Long id) {
        Book book = bookRepository.findById(id)
                .orElseThrow(() -> new BookNotFoundException(id));
        bookRepository.delete(book);
    }
}
