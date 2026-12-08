package com.library.dto.book;

import java.time.LocalDate;

public record BookDetailResponse(
        Long id,
        String isbn,
        String title,
        String author,
        String publisher,
        LocalDate publishDate,
        Long categoryId,
        String categoryName,
        Integer totalStock,
        Integer availableStock,
        String coverUrl,
        String location,
        Integer status,
        String description) {
}
