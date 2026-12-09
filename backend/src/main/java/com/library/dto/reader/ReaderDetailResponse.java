package com.library.dto.reader;

import com.library.dto.borrow.BorrowRecordResponse;

import java.util.List;

/**
 * Reader profile plus the loans currently checked out, for the circulation desk.
 */
public record ReaderDetailResponse(
        Long id,
        String cardNo,
        String name,
        String email,
        String phone,
        Integer maxBorrow,
        Integer status,
        long borrowingCount,
        List<BorrowRecordResponse> activeBorrows) {
}
