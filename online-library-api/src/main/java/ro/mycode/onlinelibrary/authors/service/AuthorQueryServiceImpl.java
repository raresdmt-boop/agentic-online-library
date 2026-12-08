package ro.mycode.onlinelibrary.authors.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ro.mycode.onlinelibrary.authors.dto.AuthorResponse;
import ro.mycode.onlinelibrary.authors.exceptions.AuthorNotFoundException;
import ro.mycode.onlinelibrary.authors.mapper.AuthorMapper;
import ro.mycode.onlinelibrary.authors.repository.AuthorRepository;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuthorQueryServiceImpl implements AuthorQueryService {

    private final AuthorRepository authorRepository;

    @Override
    public List<AuthorResponse> findAll() {
        return authorRepository.findAllByOrderByFullNameAsc().stream()
                .map(AuthorMapper::toResponse)
                .toList();
    }

    @Override
    public AuthorResponse findById(Long id) {
        return authorRepository.findById(id)
                .map(AuthorMapper::toResponse)
                .orElseThrow(() -> new AuthorNotFoundException(id));
    }
}
