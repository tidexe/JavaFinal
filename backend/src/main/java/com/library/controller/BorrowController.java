package com.library.controller;

import com.library.common.ApiResponse;
import com.library.common.PageResponse;
import com.library.dto.borrow.BorrowCreateRequest;
import com.library.dto.borrow.BorrowRecordResponse;
import com.library.dto.borrow.BorrowReturnRequest;
import com.library.entity.enums.BorrowStatus;
import com.library.service.BorrowService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/borrows")
@Validated
@Tag(name = "Circulation", description = "Borrow, return, renew and overdue records")
@RequiredArgsConstructor
public class BorrowController {

    private final BorrowService borrowService;

    @Operation(summary = "Create a borrow record at the circulation desk (LIBRARIAN)")
    @PreAuthorize("hasAnyRole('LIBRARIAN', 'ADMIN')")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<BorrowRecordResponse> borrow(@Valid @RequestBody BorrowCreateRequest request) {
        return ApiResponse.success(borrowService.borrow(request));
    }

    @Operation(summary = "Return a book (LIBRARIAN)")
    @PreAuthorize("hasAnyRole('LIBRARIAN', 'ADMIN')")
    @PutMapping("/{id}/return")
    public ApiResponse<BorrowRecordResponse> returnBook(
            @PathVariable @Min(value = 1, message = "must be >= 1") Long id,
            @Valid @RequestBody(required = false) BorrowReturnRequest request) {
        return ApiResponse.success(borrowService.returnBook(id, request));
    }

    @Operation(summary = "Renew a borrow (READER owns the record, or LIBRARIAN)")
    @PreAuthorize("hasAnyRole('READER', 'LIBRARIAN', 'ADMIN')")
    @PutMapping("/{id}/renew")
    public ApiResponse<BorrowRecordResponse> renew(
            @PathVariable @Min(value = 1, message = "must be >= 1") Long id) {
        return ApiResponse.success(borrowService.renew(id));
    }

    @Operation(summary = "Current reader's borrow records (READER)")
    @PreAuthorize("hasRole('READER')")
    @GetMapping("/my")
    public ApiResponse<PageResponse<BorrowRecordResponse>> myRecords(
            @RequestParam(required = false) BorrowStatus status,
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "must be >= 1") int page,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "must be >= 1")
            @Max(value = 100, message = "must be <= 100") int size,
            @RequestParam(required = false) String sort) {
        return ApiResponse.success(borrowService.myRecords(status, page, size, sort));
    }

    @Operation(summary = "Circulation desk list with filters (LIBRARIAN)")
    @PreAuthorize("hasAnyRole('LIBRARIAN', 'ADMIN')")
    @GetMapping
    public ApiResponse<PageResponse<BorrowRecordResponse>> list(
            @RequestParam(required = false) Long readerId,
            @RequestParam(required = false) Long bookId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) BorrowStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate borrowDateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate borrowDateTo,
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "must be >= 1") int page,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "must be >= 1")
            @Max(value = 100, message = "must be <= 100") int size,
            @RequestParam(required = false) String sort) {
        return ApiResponse.success(borrowService.list(readerId, bookId, keyword, status,
                borrowDateFrom, borrowDateTo, page, size, sort));
    }

    @Operation(summary = "Overdue records (LIBRARIAN)")
    @PreAuthorize("hasAnyRole('LIBRARIAN', 'ADMIN')")
    @GetMapping("/overdue")
    public ApiResponse<PageResponse<BorrowRecordResponse>> overdue(
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "must be >= 1") int page,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "must be >= 1")
            @Max(value = 100, message = "must be <= 100") int size,
            @RequestParam(required = false) String sort) {
        return ApiResponse.success(borrowService.overdue(page, size, sort));
    }
}
