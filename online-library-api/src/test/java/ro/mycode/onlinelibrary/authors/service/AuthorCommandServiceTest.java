package ro.mycode.onlinelibrary.authors.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ro.mycode.onlinelibrary.authors.AuthorFixtures;
import ro.mycode.onlinelibrary.authors.dto.AuthorRequest;
import ro.mycode.onlinelibrary.authors.dto.AuthorResponse;
import ro.mycode.onlinelibrary.authors.exceptions.AuthorAlreadyExistsException;
import ro.mycode.onlinelibrary.authors.exceptions.AuthorInUseException;
import ro.mycode.onlinelibrary.authors.exceptions.AuthorNotFoundException;
import ro.mycode.onlinelibrary.authors.model.Author;
import ro.mycode.onlinelibrary.authors.repository.AuthorRepository;
import ro.mycode.onlinelibrary.books.repository.BookRepository;

@ExtendWith(MockitoExtension.class)
class AuthorCommandServiceTest {

    @Mock
    private AuthorRepository authorRepository;

    @Mock
    private BookRepository bookRepository;

    @InjectMocks
    private AuthorCommandServiceImpl authorCommandService;

    @Test
    void createSavesAuthor() {
        // Arrange
        when(authorRepository.save(any(Author.class))).thenReturn(AuthorFixtures.rebreanu(1L));

        // Act
        AuthorResponse created = authorCommandService.create(AuthorFixtures.rebreanuRequest());

        // Assert
        assertThat(created).isEqualTo(AuthorFixtures.rebreanuResponse(1L));
    }

    @Test
    void createThrowsWhenNameIsTaken() {
        // Arrange
        when(authorRepository.existsByFullName(AuthorFixtures.REBREANU)).thenReturn(true);

        // Act + Assert
        assertThatThrownBy(() -> authorCommandService.create(AuthorFixtures.rebreanuRequest()))
                .isInstanceOf(AuthorAlreadyExistsException.class)
                .hasMessage("Author with name 'Liviu Rebreanu' already exists");
        verify(authorRepository, never()).save(any(Author.class));
    }

    @Test
    void updateChangesName() {
        // Arrange
        Author author = AuthorFixtures.rebreanu(1L);
        when(authorRepository.findById(1L)).thenReturn(Optional.of(author));
        when(authorRepository.save(author)).thenReturn(author);

        // Act
        authorCommandService.update(1L, new AuthorRequest(AuthorFixtures.SLAVICI));

        // Assert
        assertThat(author.getFullName()).isEqualTo(AuthorFixtures.SLAVICI);
    }

    @Test
    void updateThrowsWhenAuthorIsMissing() {
        // Arrange
        when(authorRepository.findById(99L)).thenReturn(Optional.empty());

        // Act + Assert
        assertThatThrownBy(() -> authorCommandService.update(99L, AuthorFixtures.rebreanuRequest()))
                .isInstanceOf(AuthorNotFoundException.class);
        verify(authorRepository, never()).save(any(Author.class));
    }

    @Test
    void updateThrowsWhenNameBelongsToAnotherAuthor() {
        // Arrange
        when(authorRepository.findById(2L)).thenReturn(Optional.of(AuthorFixtures.slavici(2L)));
        when(authorRepository.existsByFullNameAndIdNot(AuthorFixtures.REBREANU, 2L)).thenReturn(true);

        // Act + Assert
        assertThatThrownBy(() -> authorCommandService.update(2L, AuthorFixtures.rebreanuRequest()))
                .isInstanceOf(AuthorAlreadyExistsException.class);
        verify(authorRepository, never()).save(any(Author.class));
    }

    @Test
    void deleteRemovesAuthorWithoutBooks() {
        // Arrange
        Author author = AuthorFixtures.rebreanu(1L);
        when(authorRepository.findById(1L)).thenReturn(Optional.of(author));

        // Act
        authorCommandService.delete(1L);

        // Assert
        verify(authorRepository).delete(author);
    }

    @Test
    void deleteThrowsWhenAuthorHasBooks() {
        // Arrange
        when(authorRepository.findById(1L)).thenReturn(Optional.of(AuthorFixtures.rebreanu(1L)));
        when(bookRepository.existsByAuthorsId(1L)).thenReturn(true);

        // Act + Assert
        assertThatThrownBy(() -> authorCommandService.delete(1L))
                .isInstanceOf(AuthorInUseException.class)
                .hasMessage("Author with id 1 still has books");
        verify(authorRepository, never()).delete(any(Author.class));
    }

    @Test
    void deleteThrowsWhenAuthorIsMissing() {
        // Arrange
        when(authorRepository.findById(99L)).thenReturn(Optional.empty());

        // Act + Assert
        assertThatThrownBy(() -> authorCommandService.delete(99L))
                .isInstanceOf(AuthorNotFoundException.class);
        verify(authorRepository, never()).delete(any(Author.class));
    }
}
