package com.library.dto.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "must not be blank")
        @Size(min = 4, max = 20, message = "must be 4-20 characters")
        String username,

        @NotBlank(message = "must not be blank")
        @Size(min = 8, max = 72, message = "must be 8-72 characters")
        String password,

        @NotBlank(message = "must not be blank")
        @Size(max = 50, message = "must be at most 50 characters")
        String name,

        @Email(message = "must be a valid email address")
        @Size(max = 100, message = "must be at most 100 characters")
        String email,

        @Size(max = 20, message = "must be at most 20 characters")
        String phone) {
}
