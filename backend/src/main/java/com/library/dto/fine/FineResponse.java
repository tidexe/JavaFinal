package com.library.dto.fine;

import com.library.entity.enums.FineStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record FineResponse(
        Long id,
        Long borrowId,
        BigDecimal amount,
        FineStatus status,
        LocalDateTime paidAt,
        LocalDateTime createdAt) {
}
