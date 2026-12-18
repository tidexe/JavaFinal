package com.library.dto.category;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Partial update: every field is optional, {@code null} means "leave unchanged".
 */
public record CategoryUpdateRequest(
        @Size(max = 50, message = "must be at most 50 characters")
        String name,

        @Size(max = 20, message = "must be at most 20 characters")
        String code,

        @Positive(message = "must be positive")
        Long parentId,

        /** Explicitly move the category to the top level; cannot be combined with {@code parentId}. */
        Boolean clearParent,

        Integer sortOrder) {
}
