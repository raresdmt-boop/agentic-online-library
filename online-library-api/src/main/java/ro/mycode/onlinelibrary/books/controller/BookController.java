package ro.mycode.onlinelibrary.books.controller;

import jakarta.validation.Valid;
import java.net.URI;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import ro.mycode.onlinelibrary.books.dto.BookRequest;
import ro.mycode.onlinelibrary.books.dto.BookResponse;
import ro.mycode.onlinelibrary.books.dto.BookSearchRequest;
import ro.mycode.onlinelibrary.books.service.BookCommandService;
import ro.mycode.onlinelibrary.books.service.BookQueryService;
import ro.mycode.onlinelibrary.system.PageResponse;

@RestController
@RequestMapping("/api/books")
@RequiredArgsConstructor
public class BookController {

    private final BookQueryService bookQueryService;
    private final BookCommandService bookCommandService;

    @GetMapping
    public PageResponse<BookResponse> search(@Valid BookSearchRequest request) {
        return bookQueryService.search(request);
    }

    @GetMapping("/{id}")
    public BookResponse findById(@PathVariable Long id) {
        return bookQueryService.findById(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('BOOK_WRITE')")
    public ResponseEntity<BookResponse> create(@Valid @RequestBody BookRequest request) {
        BookResponse created = bookCommandService.create(request);
        return ResponseEntity.created(URI.create("/api/books/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('BOOK_WRITE')")
    public BookResponse update(@PathVariable Long id, @Valid @RequestBody BookRequest request) {
        return bookCommandService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('BOOK_WRITE')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        bookCommandService.delete(id);
    }
}
