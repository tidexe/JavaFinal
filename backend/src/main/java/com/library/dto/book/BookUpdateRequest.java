package com.library.dto.book;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Partial update: every field is optional, {@code null} means "leave unchanged".
 */
public record BookUpdateRequest(
        @Size(max = 20, message = "must be at most 20 characters")
        String isbn,

        @Size(max = 200, message = "must be at most 200 characters")
        String title,

        @Size(max = 100, message = "must be at most 100 characters")
        String author,

        @Size(max = 100, message = "must be at most 100 characters")
        String publisher,

        LocalDate publishDate,

        @Positive(message = "must be positive")
        Long categoryId,

        @Min(value = 0, message = "must be greater than or equal to 0")
        Integer totalStock,

        @Size(max = 255, message = "must be at most 255 characters")
        String coverUrl,

        @Size(max = 50, message = "must be at most 50 characters")
        String location,

        @Size(max = 5000, message = "must be at most 5000 characters")
        String description,

        @Min(value = 0, message = "must be 0 or 1")
        @Max(value = 1, message = "must be 0 or 1")
        Integer status) {
}
