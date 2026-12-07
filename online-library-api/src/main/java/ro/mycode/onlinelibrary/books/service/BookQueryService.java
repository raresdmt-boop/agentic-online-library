package ro.mycode.onlinelibrary.books.service;

import java.util.List;
import ro.mycode.onlinelibrary.books.dto.BookResponse;

public interface BookQueryService {

    List<BookResponse> findAll();

    BookResponse findById(Long id);
}
