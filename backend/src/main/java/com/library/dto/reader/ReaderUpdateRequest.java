package com.library.dto.reader;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * Partial update of a reader profile: {@code null} means "leave unchanged".
 */
public record ReaderUpdateRequest(
        @Size(max = 50, message = "must be at most 50 characters")
        String name,

        @Email(message = "must be a valid email address")
        @Size(max = 100, message = "must be at most 100 characters")
        String email,

        @Size(max = 20, message = "must be at most 20 characters")
        String phone,

        @Min(value = 1, message = "must be at least 1")
        @Max(value = 50, message = "must be at most 50")
        Integer maxBorrow) {
}
