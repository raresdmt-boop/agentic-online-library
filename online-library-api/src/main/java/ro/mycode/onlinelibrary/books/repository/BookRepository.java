package ro.mycode.onlinelibrary.books.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import ro.mycode.onlinelibrary.books.model.Book;

public interface BookRepository extends JpaRepository<Book, Long> {

    List<Book> findAllByOrderByTitleAsc();

    boolean existsByIsbn(String isbn);

    boolean existsByIsbnAndIdNot(String isbn, Long id);
}
