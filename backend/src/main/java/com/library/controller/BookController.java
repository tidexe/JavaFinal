package com.library.controller;

import com.library.common.ApiResponse;
import com.library.common.PageResponse;
import com.library.dto.book.BookCreateRequest;
import com.library.dto.book.BookDetailResponse;
import com.library.dto.book.BookResponse;
import com.library.dto.book.BookUpdateRequest;
import com.library.entity.enums.Role;
import com.library.security.SecurityUtils;
import com.library.service.BookService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.validation.annotation.Validated;

@RestController
@RequestMapping("/api/v1/books")
@Validated
@Tag(name = "Books", description = "Book catalogue search and maintenance")
@RequiredArgsConstructor
public class BookController {

    private final BookService bookService;

    @Operation(summary = "Search the book catalogue with pagination and filters")
    @PreAuthorize("#status == null or hasAnyRole('LIBRARIAN', 'ADMIN')")
    @GetMapping
    public ApiResponse<PageResponse<BookResponse>> search(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Boolean available,
            @RequestParam(required = false) Integer status,
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "must be >= 1") int page,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "must be >= 1")
            @Max(value = 100, message = "must be <= 100") int size,
            @RequestParam(defaultValue = "createdAt,desc") String sort) {
        // Readers only ever browse on-shelf titles; staff control `status` explicitly.
        Integer effectiveStatus = status;
        if (effectiveStatus == null) {
            boolean staff = SecurityUtils.currentUser()
                    .map(user -> user.role() == Role.LIBRARIAN || user.role() == Role.ADMIN)
                    .orElse(false);
            if (!staff) {
                effectiveStatus = 1;
            }
        }
        return ApiResponse.success(
                bookService.search(keyword, categoryId, available, effectiveStatus, page, size, sort));
    }

    @Operation(summary = "Get a book by id")
    @GetMapping("/{id}")
    public ApiResponse<BookDetailResponse> get(@PathVariable Long id) {
        return ApiResponse.success(bookService.get(id));
    }

    @Operation(summary = "Create a book (LIBRARIAN)")
    @PreAuthorize("hasAnyRole('LIBRARIAN', 'ADMIN')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<BookResponse> create(@Valid @RequestBody BookCreateRequest request) {
        return ApiResponse.success(bookService.create(request));
    }

    @Operation(summary = "Update a book (LIBRARIAN)")
    @PreAuthorize("hasAnyRole('LIBRARIAN', 'ADMIN')")
    @PutMapping("/{id}")
    public ApiResponse<BookResponse> update(@PathVariable Long id,
                                            @Valid @RequestBody BookUpdateRequest request) {
        return ApiResponse.success(bookService.update(id, request));
    }

    @Operation(summary = "Delete a book (ADMIN)")
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        bookService.delete(id);
        return ApiResponse.success();
    }
}
