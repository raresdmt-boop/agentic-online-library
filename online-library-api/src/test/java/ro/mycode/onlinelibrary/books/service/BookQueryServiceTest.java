package ro.mycode.onlinelibrary.books.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ro.mycode.onlinelibrary.books.BookFixtures;
import ro.mycode.onlinelibrary.books.dto.BookResponse;
import ro.mycode.onlinelibrary.books.exceptions.BookNotFoundException;
import ro.mycode.onlinelibrary.books.repository.BookRepository;

@ExtendWith(MockitoExtension.class)
class BookQueryServiceTest {

    @Mock
    private BookRepository bookRepository;

    @InjectMocks
    private BookQueryServiceImpl bookQueryService;

    @Test
    void findAllReturnsBooksInRepositoryOrder() {
        // Arrange
        when(bookRepository.findAllByOrderByTitleAsc())
                .thenReturn(List.of(BookFixtures.ion(1L), BookFixtures.mara(2L)));

        // Act
        List<BookResponse> books = bookQueryService.findAll();

        // Assert
        assertThat(books).extracting(BookResponse::title).containsExactly("Ion", "Mara");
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
