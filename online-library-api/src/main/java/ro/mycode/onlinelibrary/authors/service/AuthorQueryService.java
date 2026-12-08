package ro.mycode.onlinelibrary.authors.service;

import java.util.List;
import ro.mycode.onlinelibrary.authors.dto.AuthorResponse;

public interface AuthorQueryService {

    List<AuthorResponse> findAll();

    AuthorResponse findById(Long id);
}
