package ro.mycode.onlinelibrary.books.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ro.mycode.onlinelibrary.authors.AuthorFixtures;
import ro.mycode.onlinelibrary.authors.exceptions.AuthorNotFoundException;
import ro.mycode.onlinelibrary.authors.model.Author;
import ro.mycode.onlinelibrary.authors.repository.AuthorRepository;
import ro.mycode.onlinelibrary.books.BookFixtures;
import ro.mycode.onlinelibrary.books.dto.BookRequest;
import ro.mycode.onlinelibrary.books.exceptions.BookAlreadyExistsException;
import ro.mycode.onlinelibrary.books.exceptions.BookHasLoansException;
import ro.mycode.onlinelibrary.books.exceptions.BookNotFoundException;
import ro.mycode.onlinelibrary.books.exceptions.TotalCopiesBelowBorrowedException;
import ro.mycode.onlinelibrary.books.model.Book;
import ro.mycode.onlinelibrary.books.dto.BookResponse;
import ro.mycode.onlinelibrary.books.repository.BookRepository;
import ro.mycode.onlinelibrary.loans.repository.LoanRepository;

@ExtendWith(MockitoExtension.class)
class BookCommandServiceTest {

    @Mock
    private BookRepository bookRepository;

    @Mock
    private AuthorRepository authorRepository;

    @Mock
    private LoanRepository loanRepository;

    private BookCommandServiceImpl bookCommandService;

    @BeforeEach
    void createService() {
        Clock clock = Clock.fixed(Instant.parse("2026-01-15T10:00:00.123456789Z"), ZoneOffset.UTC);
        bookCommandService = new BookCommandServiceImpl(bookRepository, authorRepository, loanRepository, clock);
    }

    @Test
    void createSavesBookWithCreationTimeFromClock() {
        // Arrange
        stubAuthor();
        when(bookRepository.existsByIsbn(BookFixtures.ION_ISBN)).thenReturn(false);
        when(bookRepository.save(any(Book.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // Act
        bookCommandService.create(BookFixtures.ionRequest());

        // Assert
        ArgumentCaptor<Book> saved = ArgumentCaptor.forClass(Book.class);
        verify(bookRepository).save(saved.capture());
        assertThat(saved.getValue().getIsbn()).isEqualTo(BookFixtures.ION_ISBN);
        assertThat(saved.getValue().getAuthors()).extracting(Author::getFullName).containsExactly("Liviu Rebreanu");
        assertThat(saved.getValue().getCreatedAt()).isEqualTo(Instant.parse("2026-01-15T10:00:00.123456Z"));
    }

    @Test
    void createThrowsWhenIsbnIsTaken() {
        // Arrange
        stubAuthor();
        when(bookRepository.existsByIsbn(BookFixtures.ION_ISBN)).thenReturn(true);

        // Act + Assert
        assertThatThrownBy(() -> bookCommandService.create(BookFixtures.ionRequest()))
                .isInstanceOf(BookAlreadyExistsException.class)
                .hasMessage("Book with ISBN '9789734612345' already exists");
        verify(bookRepository, never()).save(any(Book.class));
    }

    @Test
    void updateCopiesRequestFieldsAndKeepsCreationTime() {
        // Arrange
        Book ion = BookFixtures.ion(1L);
        Instant createdAt = ion.getCreatedAt();
        BookRequest request = new BookRequest(BookFixtures.MARA_ISBN, "Mara", 1906, 5, List.of(2L));
        when(authorRepository.findAllByIdInOrderByFullNameAsc(List.of(2L)))
                .thenReturn(List.of(AuthorFixtures.slavici(2L)));
        when(bookRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(ion));
        when(bookRepository.existsByIsbnAndIdNot(BookFixtures.MARA_ISBN, 1L)).thenReturn(false);
        when(bookRepository.save(ion)).thenReturn(ion);

        // Act
        bookCommandService.update(1L, request);

        // Assert
        assertThat(ion.getIsbn()).isEqualTo(BookFixtures.MARA_ISBN);
        assertThat(ion.getTitle()).isEqualTo("Mara");
        assertThat(ion.getPublishedYear()).isEqualTo(1906);
        assertThat(ion.getTotalCopies()).isEqualTo(5);
        assertThat(ion.getAuthors()).extracting(Author::getFullName).containsExactly("Ioan Slavici");
        assertThat(ion.getCreatedAt()).isEqualTo(createdAt);
    }

    @Test
    void updateThrowsWhenBookIsMissing() {
        // Arrange
        when(bookRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

        // Act + Assert
        assertThatThrownBy(() -> bookCommandService.update(99L, BookFixtures.ionRequest()))
                .isInstanceOf(BookNotFoundException.class);
    }

    @Test
    void updateThrowsWhenIsbnBelongsToAnotherBook() {
        // Arrange
        when(bookRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(BookFixtures.mara(2L)));
        stubAuthor();
        when(bookRepository.existsByIsbnAndIdNot(BookFixtures.ION_ISBN, 2L)).thenReturn(true);

        // Act + Assert
        assertThatThrownBy(() -> bookCommandService.update(2L, BookFixtures.ionRequest()))
                .isInstanceOf(BookAlreadyExistsException.class);
        verify(bookRepository, never()).save(any(Book.class));
    }

    @Test
    void deleteRemovesExistingBook() {
        // Arrange
        Book ion = BookFixtures.ion(1L);
        when(bookRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(ion));

        // Act
        bookCommandService.delete(1L);

        // Assert
        verify(bookRepository).delete(ion);
    }

    @Test
    void deleteThrowsWhenBookIsMissing() {
        // Arrange
        when(bookRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

        // Act + Assert
        assertThatThrownBy(() -> bookCommandService.delete(99L))
                .isInstanceOf(BookNotFoundException.class);
    }

    @Test
    void createThrowsWhenAnAuthorIsMissing() {
        // Arrange
        BookRequest request = new BookRequest(BookFixtures.ION_ISBN, "Ion", 1920, 3, List.of(1L, 9L));
        when(authorRepository.findAllByIdInOrderByFullNameAsc(List.of(1L, 9L)))
                .thenReturn(List.of(AuthorFixtures.rebreanu(1L)));

        // Act + Assert
        assertThatThrownBy(() -> bookCommandService.create(request))
                .isInstanceOf(AuthorNotFoundException.class)
                .hasMessage("Author with id 9 was not found");
        verify(bookRepository, never()).save(any(Book.class));
    }

    @Test
    void updateThrowsAndKeepsBookWhenAnAuthorIsMissing() {
        // Arrange
        Book mara = BookFixtures.mara(2L);
        when(bookRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(mara));
        when(authorRepository.findAllByIdInOrderByFullNameAsc(List.of(1L))).thenReturn(List.of());

        // Act + Assert
        assertThatThrownBy(() -> bookCommandService.update(2L, BookFixtures.ionRequest()))
                .isInstanceOf(AuthorNotFoundException.class);
        assertThat(mara.getTitle()).isEqualTo("Mara");
        verify(bookRepository, never()).save(any(Book.class));
    }

    @Test
    void updateReportsAvailableCopiesAsTotalMinusNotReturned() {
        // Arrange
        Book ion = BookFixtures.ion(1L);
        stubAuthor();
        when(bookRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(ion));
        when(loanRepository.countByBookIdAndReturnedAtIsNull(1L)).thenReturn(2L);
        when(bookRepository.save(ion)).thenReturn(ion);

        // Act
        BookResponse response = bookCommandService.update(1L, new BookRequest(BookFixtures.ION_ISBN, "Ion", 1920, 5,
                List.of(1L)));

        // Assert
        assertThat(response.totalCopies()).isEqualTo(5);
        assertThat(response.availableCopies()).isEqualTo(3);
    }

    @Test
    void updateAllowsTotalCopiesEqualToTheCopiesNotReturned() {
        // Arrange
        Book ion = BookFixtures.ion(1L);
        stubAuthor();
        when(bookRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(ion));
        when(loanRepository.countByBookIdAndReturnedAtIsNull(1L)).thenReturn(2L);
        when(bookRepository.save(ion)).thenReturn(ion);

        // Act
        BookResponse response = bookCommandService.update(1L, new BookRequest(BookFixtures.ION_ISBN, "Ion", 1920, 2,
                List.of(1L)));

        // Assert
        assertThat(response.availableCopies()).isZero();
        verify(bookRepository).save(ion);
    }

    @Test
    void updateThrowsAndKeepsBookWhenTotalCopiesAreBelowTheCopiesNotReturned() {
        // Arrange
        Book ion = BookFixtures.ion(1L);
        stubAuthor();
        when(bookRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(ion));
        when(loanRepository.countByBookIdAndReturnedAtIsNull(1L)).thenReturn(2L);

        // Act + Assert
        assertThatThrownBy(() -> bookCommandService.update(1L, new BookRequest(BookFixtures.ION_ISBN, "Ion nou", 1920,
                1, List.of(1L))))
                .isInstanceOf(TotalCopiesBelowBorrowedException.class)
                .hasMessage("Total copies 1 is below the 2 copies not returned");
        assertThat(ion.getTotalCopies()).isEqualTo(3);
        assertThat(ion.getTitle()).isEqualTo("Ion");
        verify(bookRepository, never()).save(any(Book.class));
    }

    @Test
    void deleteThrowsAndKeepsBookWhenItHasLoans() {
        // Arrange
        Book ion = BookFixtures.ion(1L);
        when(bookRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(ion));
        when(loanRepository.existsByBookId(1L)).thenReturn(true);

        // Act + Assert
        assertThatThrownBy(() -> bookCommandService.delete(1L))
                .isInstanceOf(BookHasLoansException.class)
                .hasMessage("Book with id 1 has loans and cannot be deleted");
        verify(bookRepository, never()).delete(any(Book.class));
    }

    private void stubAuthor() {
        when(authorRepository.findAllByIdInOrderByFullNameAsc(List.of(1L)))
                .thenReturn(List.of(AuthorFixtures.rebreanu(1L)));
    }
}
