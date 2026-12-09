package com.library.dto.report;

import java.time.LocalDate;

public record BorrowTrendPoint(LocalDate date, long borrowCount, long returnCount) {
}
