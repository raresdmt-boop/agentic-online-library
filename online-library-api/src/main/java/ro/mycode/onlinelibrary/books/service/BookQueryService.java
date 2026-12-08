package ro.mycode.onlinelibrary.books.service;

import ro.mycode.onlinelibrary.books.dto.BookResponse;
import ro.mycode.onlinelibrary.books.dto.BookSearchRequest;
import ro.mycode.onlinelibrary.system.PageResponse;

public interface BookQueryService {

    PageResponse<BookResponse> search(BookSearchRequest request);

    BookResponse findById(Long id);
}
