package ro.mycode.onlinelibrary.authors.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AuthorRequest(@NotBlank @Size(max = 120) String fullName) {
}
