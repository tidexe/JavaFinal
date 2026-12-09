package com.library.dto.reader;

/**
 * Reader row used by the member list. {@code borrowingCount} is the number of
 * active loans (BORROWED + OVERDUE) at the time of the query.
 */
public record ReaderResponse(
        Long id,
        String cardNo,
        String name,
        String email,
        String phone,
        Integer maxBorrow,
        Integer status,
        long borrowingCount) {
}
