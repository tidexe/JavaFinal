package com.library.dto.report;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Dashboard payload from docs/API.md §8.1.
 */
public record ReportSummaryResponse(
        long totalBooks,
        long totalAvailable,
        long totalReaders,
        long activeBorrows,
        long overdueBorrows,
        BigDecimal unpaidFineTotal,
        List<BorrowTrendPoint> borrowTrend,
        List<TopBookStat> topBooks,
        List<CategoryDistribution> categoryDistribution) {
}
