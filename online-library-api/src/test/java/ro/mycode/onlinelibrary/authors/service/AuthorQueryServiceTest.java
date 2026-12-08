package ro.mycode.onlinelibrary.authors.service;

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
import ro.mycode.onlinelibrary.authors.AuthorFixtures;
import ro.mycode.onlinelibrary.authors.dto.AuthorResponse;
import ro.mycode.onlinelibrary.authors.exceptions.AuthorNotFoundException;
import ro.mycode.onlinelibrary.authors.repository.AuthorRepository;

@ExtendWith(MockitoExtension.class)
class AuthorQueryServiceTest {

    @Mock
    private AuthorRepository authorRepository;

    @InjectMocks
    private AuthorQueryServiceImpl authorQueryService;

    @Test
    void findAllReturnsAuthorsInRepositoryOrder() {
        // Arrange
        when(authorRepository.findAllByOrderByFullNameAsc())
                .thenReturn(List.of(AuthorFixtures.slavici(2L), AuthorFixtures.rebreanu(1L)));

        // Act
        List<AuthorResponse> authors = authorQueryService.findAll();

        // Assert
        assertThat(authors).extracting(AuthorResponse::fullName)
                .containsExactly(AuthorFixtures.SLAVICI, AuthorFixtures.REBREANU);
    }

    @Test
    void findByIdReturnsAuthor() {
        // Arrange
        when(authorRepository.findById(1L)).thenReturn(Optional.of(AuthorFixtures.rebreanu(1L)));

        // Act
        AuthorResponse author = authorQueryService.findById(1L);

        // Assert
        assertThat(author).isEqualTo(AuthorFixtures.rebreanuResponse(1L));
    }

    @Test
    void findByIdThrowsWhenAuthorIsMissing() {
        // Arrange
        when(authorRepository.findById(99L)).thenReturn(Optional.empty());

        // Act + Assert
        assertThatThrownBy(() -> authorQueryService.findById(99L))
                .isInstanceOf(AuthorNotFoundException.class)
                .hasMessage("Author with id 99 was not found");
    }
}
