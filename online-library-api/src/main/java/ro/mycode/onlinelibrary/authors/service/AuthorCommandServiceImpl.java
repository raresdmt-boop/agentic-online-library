package ro.mycode.onlinelibrary.authors.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ro.mycode.onlinelibrary.authors.dto.AuthorRequest;
import ro.mycode.onlinelibrary.authors.dto.AuthorResponse;
import ro.mycode.onlinelibrary.authors.exceptions.AuthorAlreadyExistsException;
import ro.mycode.onlinelibrary.authors.exceptions.AuthorInUseException;
import ro.mycode.onlinelibrary.authors.exceptions.AuthorNotFoundException;
import ro.mycode.onlinelibrary.authors.mapper.AuthorMapper;
import ro.mycode.onlinelibrary.authors.model.Author;
import ro.mycode.onlinelibrary.authors.repository.AuthorRepository;
import ro.mycode.onlinelibrary.books.repository.BookRepository;

@Service
@RequiredArgsConstructor
@Transactional
public class AuthorCommandServiceImpl implements AuthorCommandService {

    private final AuthorRepository authorRepository;
    private final BookRepository bookRepository;

    @Override
    public AuthorResponse create(AuthorRequest request) {
        if (authorRepository.existsByFullName(request.fullName())) {
            throw new AuthorAlreadyExistsException(request.fullName());
        }
        Author saved = authorRepository.save(AuthorMapper.toEntity(request));
        return AuthorMapper.toResponse(saved);
    }

    @Override
    public AuthorResponse update(Long id, AuthorRequest request) {
        Author author = authorRepository.findById(id)
                .orElseThrow(() -> new AuthorNotFoundException(id));
        if (authorRepository.existsByFullNameAndIdNot(request.fullName(), id)) {
            throw new AuthorAlreadyExistsException(request.fullName());
        }
        AuthorMapper.copyToEntity(request, author);
        return AuthorMapper.toResponse(authorRepository.save(author));
    }

    @Override
    public void delete(Long id) {
        Author author = authorRepository.findById(id)
                .orElseThrow(() -> new AuthorNotFoundException(id));
        if (bookRepository.existsByAuthorsId(id)) {
            throw new AuthorInUseException(id);
        }
        authorRepository.delete(author);
    }
}
