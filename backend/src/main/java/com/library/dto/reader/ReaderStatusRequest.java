package com.library.dto.reader;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record ReaderStatusRequest(
        @NotNull(message = "must not be null")
        @Min(value = 0, message = "must be 0 or 1")
        @Max(value = 1, message = "must be 0 or 1")
        Integer status) {
}
