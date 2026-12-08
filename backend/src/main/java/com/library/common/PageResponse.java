package com.library.common;

import org.springframework.data.domain.Page;

import java.util.List;

/**
 * Pagination payload. Spring Data pages are 0-based; the API contract is 1-based.
 */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(
                page.getContent(),
                page.getNumber() + 1,
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }
}
