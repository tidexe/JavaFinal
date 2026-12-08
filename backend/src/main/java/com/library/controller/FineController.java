package com.library.controller;

import com.library.common.ApiResponse;
import com.library.common.PageResponse;
import com.library.dto.fine.FineResponse;
import com.library.entity.enums.FineStatus;
import com.library.service.FineService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/fines")
@Validated
@Tag(name = "Fines", description = "Overdue fines (read-only in v1)")
@RequiredArgsConstructor
public class FineController {

    private final FineService fineService;

    @Operation(summary = "Current reader's fines (READER)")
    @PreAuthorize("hasRole('READER')")
    @GetMapping("/my")
    public ApiResponse<PageResponse<FineResponse>> myFines(
            @RequestParam(required = false) FineStatus status,
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "must be >= 1") int page,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "must be >= 1")
            @Max(value = 100, message = "must be <= 100") int size,
            @RequestParam(required = false) String sort) {
        return ApiResponse.success(fineService.myFines(status, page, size, sort));
    }

    @Operation(summary = "All fines with filters (LIBRARIAN)")
    @PreAuthorize("hasAnyRole('LIBRARIAN', 'ADMIN')")
    @GetMapping
    public ApiResponse<PageResponse<FineResponse>> list(
            @RequestParam(required = false) FineStatus status,
            @RequestParam(required = false) Long readerId,
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "must be >= 1") int page,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "must be >= 1")
            @Max(value = 100, message = "must be <= 100") int size,
            @RequestParam(required = false) String sort) {
        return ApiResponse.success(fineService.list(status, readerId, page, size, sort));
    }
}
