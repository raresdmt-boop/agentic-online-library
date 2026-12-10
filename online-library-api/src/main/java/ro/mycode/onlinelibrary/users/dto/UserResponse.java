package ro.mycode.onlinelibrary.users.dto;

import java.util.List;

public record UserResponse(String id, String email, String fullName, List<String> roles, List<String> authorities) {
}
