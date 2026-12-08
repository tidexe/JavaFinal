package com.library.service;

import com.library.common.PageResponse;
import com.library.dto.book.BookCreateRequest;
import com.library.dto.book.BookDetailResponse;
import com.library.dto.book.BookResponse;
import com.library.dto.book.BookUpdateRequest;

public interface BookService {

    PageResponse<BookResponse> search(String keyword, Long categoryId, Boolean available,
                                      Integer status, int page, int size, String sort);

    BookDetailResponse get(Long id);

    BookResponse create(BookCreateRequest request);

    BookResponse update(Long id, BookUpdateRequest request);

    void delete(Long id);
}
