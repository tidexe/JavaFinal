package com.library.dto.borrow;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record BorrowCreateRequest(
        @NotNull(message = "must not be null")
        Long readerId,

        @NotNull(message = "must not be null")
        Long bookId,

        @Min(value = 1, message = "must be at least 1 day")
        @Max(value = 365, message = "must be at most 365 days")
        Integer loanDays) {
}
