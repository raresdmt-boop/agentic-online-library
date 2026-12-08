package ro.mycode.onlinelibrary.books.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import ro.mycode.onlinelibrary.books.BookFixtures;
import ro.mycode.onlinelibrary.books.dto.BookResponse;
import ro.mycode.onlinelibrary.books.dto.BookSearchRequest;
import ro.mycode.onlinelibrary.books.exceptions.BookNotFoundException;
import ro.mycode.onlinelibrary.books.repository.BookRepository;
import ro.mycode.onlinelibrary.system.PageResponse;

@ExtendWith(MockitoExtension.class)
class BookQueryServiceTest {

    @Mock
    private BookRepository bookRepository;

    @InjectMocks
    private BookQueryServiceImpl bookQueryService;

    @Test
    @SuppressWarnings("unchecked")
    void searchAsksForTheRequestedPageWithIdAsTieBreaker() {
        // Arrange
        Pageable expected = PageRequest.of(1, 2, Sort.by(Sort.Direction.DESC, "publishedYear")
                .and(Sort.by(Sort.Direction.ASC, "id")));
        when(bookRepository.findAll(any(Specification.class), eq(expected)))
                .thenReturn(new PageImpl<>(List.of(BookFixtures.ion(1L)), expected, 3));

        // Act
        PageResponse<BookResponse> page = bookQueryService.search(
                new BookSearchRequest(null, null, 1, 2, "publishedYear", "desc"));

        // Assert
        assertThat(page.content()).containsExactly(BookFixtures.ionResponse(1L));
        assertThat(page.page()).isEqualTo(1);
        assertThat(page.size()).isEqualTo(2);
        assertThat(page.totalElements()).isEqualTo(3);
        assertThat(page.totalPages()).isEqualTo(2);
    }

    @Test
    void findByIdReturnsBookWithAllCopiesAvailable() {
        // Arrange
        when(bookRepository.findById(1L)).thenReturn(Optional.of(BookFixtures.ion(1L)));

        // Act
        BookResponse book = bookQueryService.findById(1L);

        // Assert
        assertThat(book).isEqualTo(BookFixtures.ionResponse(1L));
    }

    @Test
    void findByIdThrowsWhenBookIsMissing() {
        // Arrange
        when(bookRepository.findById(99L)).thenReturn(Optional.empty());

        // Act + Assert
        assertThatThrownBy(() -> bookQueryService.findById(99L))
                .isInstanceOf(BookNotFoundException.class)
                .hasMessage("Book with id 99 was not found");
    }
}
