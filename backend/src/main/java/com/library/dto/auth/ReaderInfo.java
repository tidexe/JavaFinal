package com.library.dto.auth;

public record ReaderInfo(
        Long id,
        String cardNo,
        String name,
        String email,
        String phone,
        Integer maxBorrow,
        long borrowingCount,
        Integer status) {
}
