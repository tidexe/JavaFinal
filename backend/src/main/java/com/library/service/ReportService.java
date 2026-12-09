package com.library.service;

import com.library.dto.report.ReportSummaryResponse;

import java.time.LocalDate;

public interface ReportService {

    /**
     * Dashboard statistics over an inclusive date range. {@code null} bounds fall
     * back to the last 30 days ending today.
     */
    ReportSummaryResponse summary(LocalDate from, LocalDate to);
}
