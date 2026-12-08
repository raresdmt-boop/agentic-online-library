package ro.mycode.onlinelibrary.authors.repository;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import ro.mycode.onlinelibrary.authors.model.Author;

public interface AuthorRepository extends JpaRepository<Author, Long> {

    List<Author> findAllByOrderByFullNameAsc();

    List<Author> findAllByIdInOrderByFullNameAsc(Collection<Long> ids);

    boolean existsByFullName(String fullName);

    boolean existsByFullNameAndIdNot(String fullName, Long id);
}
