package com.library.dto.borrow;

import com.library.entity.enums.BorrowStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Borrow record as returned by circulation endpoints. {@code overdueDays} is the
 * current number of days past due (0 for returned records).
 */
public record BorrowRecordResponse(
        Long id,
        Long readerId,
        String readerName,
        String readerCardNo,
        Long bookId,
        String bookTitle,
        String bookIsbn,
        LocalDateTime borrowDate,
        LocalDateTime dueDate,
        LocalDateTime returnDate,
        BorrowStatus status,
        Integer renewCount,
        long overdueDays,
        BigDecimal fineAmount,
        String remark) {
}
