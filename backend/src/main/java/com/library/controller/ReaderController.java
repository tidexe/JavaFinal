package com.library.controller;

import com.library.common.ApiResponse;
import com.library.common.PageResponse;
import com.library.dto.reader.ReaderDetailResponse;
import com.library.dto.reader.ReaderResponse;
import com.library.dto.reader.ReaderStatusRequest;
import com.library.dto.reader.ReaderUpdateRequest;
import com.library.service.ReaderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/readers")
@Validated
@Tag(name = "Readers", description = "Reader directory and membership status")
@RequiredArgsConstructor
public class ReaderController {

    private final ReaderService readerService;

    @Operation(summary = "Paginated reader list (LIBRARIAN)")
    @PreAuthorize("hasAnyRole('LIBRARIAN', 'ADMIN')")
    @GetMapping
    public ApiResponse<PageResponse<ReaderResponse>> search(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer status,
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "must be >= 1") int page,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "must be >= 1")
            @Max(value = 100, message = "must be <= 100") int size,
            @RequestParam(required = false) String sort) {
        return ApiResponse.success(readerService.search(keyword, status, page, size, sort));
    }

    @Operation(summary = "Reader detail with active loans (LIBRARIAN)")
    @PreAuthorize("hasAnyRole('LIBRARIAN', 'ADMIN')")
    @GetMapping("/{id}")
    public ApiResponse<ReaderDetailResponse> get(
            @PathVariable @Min(value = 1, message = "must be >= 1") Long id) {
        return ApiResponse.success(readerService.get(id));
    }

    @Operation(summary = "Update a reader profile (LIBRARIAN)")
    @PreAuthorize("hasAnyRole('LIBRARIAN', 'ADMIN')")
    @PutMapping("/{id}")
    public ApiResponse<ReaderResponse> update(
            @PathVariable @Min(value = 1, message = "must be >= 1") Long id,
            @Valid @RequestBody ReaderUpdateRequest request) {
        return ApiResponse.success(readerService.update(id, request));
    }

    @Operation(summary = "Enable / disable a reader account (ADMIN)")
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{id}/status")
    public ApiResponse<ReaderResponse> updateStatus(
            @PathVariable @Min(value = 1, message = "must be >= 1") Long id,
            @Valid @RequestBody ReaderStatusRequest request) {
        return ApiResponse.success(readerService.updateStatus(id, request));
    }
}
