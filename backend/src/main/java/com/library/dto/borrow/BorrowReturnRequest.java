package com.library.dto.borrow;

import jakarta.validation.constraints.Size;

public record BorrowReturnRequest(
        @Size(max = 255, message = "must be at most 255 characters")
        String remark) {
}
