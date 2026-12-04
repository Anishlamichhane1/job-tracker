package com.jobtrail.auth;

import java.time.Instant;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request and response shapes for the auth endpoints. Records give us constructor,
 * getters, equals and toString for free.
 */
public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(min = 8, max = 72, message = "must be 8 to 72 characters") String password) {

        // Never print the password, even by accident in a log line.
        @Override
        public String toString() {
            return "RegisterRequest[email=" + email + "]";
        }
    }

    public record LoginRequest(@NotBlank String email, @NotBlank String password) {

        @Override
        public String toString() {
            return "LoginRequest[email=" + email + "]";
        }
    }

    public record UserDto(Long id, String email, Instant createdAt) {
        static UserDto from(User user) {
            return new UserDto(user.getId(), user.getEmail(), user.getCreatedAt());
        }
    }

    public record AuthResponse(String token, UserDto user) {
    }
}
