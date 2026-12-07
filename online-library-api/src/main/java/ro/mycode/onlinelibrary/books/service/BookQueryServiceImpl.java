package ro.mycode.onlinelibrary.books.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ro.mycode.onlinelibrary.books.dto.BookResponse;
import ro.mycode.onlinelibrary.books.exceptions.BookNotFoundException;
import ro.mycode.onlinelibrary.books.mapper.BookMapper;
import ro.mycode.onlinelibrary.books.repository.BookRepository;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BookQueryServiceImpl implements BookQueryService {

    private final BookRepository bookRepository;

    @Override
    public List<BookResponse> findAll() {
        return bookRepository.findAllByOrderByTitleAsc().stream()
                .map(BookMapper::toResponse)
                .toList();
    }

    @Override
    public BookResponse findById(Long id) {
        return bookRepository.findById(id)
                .map(BookMapper::toResponse)
                .orElseThrow(() -> new BookNotFoundException(id));
    }
}
