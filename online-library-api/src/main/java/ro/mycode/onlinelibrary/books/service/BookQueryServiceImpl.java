package ro.mycode.onlinelibrary.books.service;

import lombok.RequiredArgsConstructor;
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
import ro.mycode.onlinelibrary.system.PageResponse;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BookQueryServiceImpl implements BookQueryService {

    private final BookRepository bookRepository;

    @Override
    public PageResponse<BookResponse> search(BookSearchRequest request) {
        Specification<Book> specification = Specification
                .where(BookSpecifications.hasAuthor(request.authorId()))
                .and(BookSpecifications.titleContains(request.search()));
        Sort sort = Sort.by(Sort.Direction.fromString(request.direction()), request.sort())
                .and(Sort.by(Sort.Direction.ASC, "id"));
        Pageable pageable = PageRequest.of(request.page(), request.size(), sort);
        return PageResponse.from(bookRepository.findAll(specification, pageable)
                .map(BookMapper::toResponse));
    }

    @Override
    public BookResponse findById(Long id) {
        return bookRepository.findById(id)
                .map(BookMapper::toResponse)
                .orElseThrow(() -> new BookNotFoundException(id));
    }
}
