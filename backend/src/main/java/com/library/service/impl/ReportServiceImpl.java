package com.library.service.impl;

import com.library.common.BusinessException;
import com.library.common.ErrorCode;
import com.library.dto.report.BorrowTrendPoint;
import com.library.dto.report.CategoryDistribution;
import com.library.dto.report.ReportSummaryResponse;
import com.library.dto.report.TopBookStat;
import com.library.entity.Book;
import com.library.entity.enums.BorrowStatus;
import com.library.entity.enums.FineStatus;
import com.library.repository.BookCategoryRepository;
import com.library.repository.BookRepository;
import com.library.repository.BorrowRecordRepository;
import com.library.repository.FineRepository;
import com.library.repository.ReaderRepository;
import com.library.service.ReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ReportServiceImpl implements ReportService {

    private static final ZoneId SERVER_ZONE = ZoneId.of("Asia/Shanghai");
    private static final List<BorrowStatus> ACTIVE_STATUSES =
            List.of(BorrowStatus.BORROWED, BorrowStatus.OVERDUE);
    private static final int TOP_BOOK_LIMIT = 5;
    private static final int MAX_RANGE_DAYS = 366;

    private final BookRepository bookRepository;
    private final BookCategoryRepository categoryRepository;
    private final ReaderRepository readerRepository;
    private final BorrowRecordRepository borrowRecordRepository;
    private final FineRepository fineRepository;

    @Override
    @Transactional(readOnly = true)
    public ReportSummaryResponse summary(LocalDate from, LocalDate to) {
        LocalDate end = to == null ? LocalDate.now(SERVER_ZONE) : to;
        LocalDate start = from == null ? end.minusDays(29) : from;
        if (start.isAfter(end)) {
            throw new BusinessException(ErrorCode.INVALID_PARAMETER, "from must not be after to");
        }
        if (ChronoUnit.DAYS.between(start, end) + 1 > MAX_RANGE_DAYS) {
            throw new BusinessException(ErrorCode.INVALID_PARAMETER,
                    "Date range must not exceed " + MAX_RANGE_DAYS + " days");
        }
        LocalDateTime rangeStart = start.atStartOfDay();
        LocalDateTime rangeEnd = end.plusDays(1).atStartOfDay().minusNanos(1);
        LocalDateTime now = LocalDateTime.now(SERVER_ZONE);

        long totalBooks = bookRepository.count();
        long totalAvailable = bookRepository.sumAvailableStock();
        long totalReaders = readerRepository.count();
        long activeBorrows = borrowRecordRepository.countByStatusIn(ACTIVE_STATUSES);
        long overdueBorrows = borrowRecordRepository.countOverdue(
                BorrowStatus.OVERDUE, BorrowStatus.BORROWED, now);
        BigDecimal unpaidFineTotal = fineRepository.sumAmountByStatus(FineStatus.UNPAID);

        Map<LocalDate, Long> borrowsByDay = toDayCounts(
                borrowRecordRepository.countBorrowsByDay(rangeStart, rangeEnd), 1);
        Map<LocalDate, Long> returnsByDay = toDayCounts(
                borrowRecordRepository.countReturnsByDay(rangeStart, rangeEnd), 1);

        return new ReportSummaryResponse(
                totalBooks,
                totalAvailable,
                totalReaders,
                activeBorrows,
                overdueBorrows,
                unpaidFineTotal == null ? BigDecimal.ZERO : unpaidFineTotal,
                buildTrend(start, end, borrowsByDay, returnsByDay),
                buildTopBooks(borrowRecordRepository.topBorrowedBooks(
                        rangeStart, rangeEnd, PageRequest.of(0, TOP_BOOK_LIMIT))),
                buildCategoryDistribution());
    }

    private Map<LocalDate, Long> toDayCounts(List<Object[]> rows, int countColumn) {
        Map<LocalDate, Long> result = new HashMap<>();
        for (Object[] row : rows) {
            LocalDate day = toLocalDate(row[0]);
            long count = ((Number) row[countColumn]).longValue();
            if (day != null) {
                result.merge(day, count, Long::sum);
            }
        }
        return result;
    }

    private LocalDate toLocalDate(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDate localDate) {
            return localDate;
        }
        if (value instanceof Date sqlDate) {
            return sqlDate.toLocalDate();
        }
        if (value instanceof LocalDateTime dateTime) {
            return dateTime.toLocalDate();
        }
        return LocalDate.parse(value.toString());
    }

    private List<BorrowTrendPoint> buildTrend(LocalDate start, LocalDate end,
                                              Map<LocalDate, Long> borrowsByDay,
                                              Map<LocalDate, Long> returnsByDay) {
        Map<LocalDate, long[]> buckets = new LinkedHashMap<>();
        for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(1)) {
            buckets.put(date, new long[2]);
        }
        borrowsByDay.forEach((date, count) -> {
            long[] bucket = buckets.get(date);
            if (bucket != null) {
                bucket[0] += count;
            }
        });
        returnsByDay.forEach((date, count) -> {
            long[] bucket = buckets.get(date);
            if (bucket != null) {
                bucket[1] += count;
            }
        });

        List<BorrowTrendPoint> trend = new ArrayList<>(buckets.size());
        buckets.forEach((date, counts) ->
                trend.add(new BorrowTrendPoint(date, counts[0], counts[1])));
        return trend;
    }

    private List<TopBookStat> buildTopBooks(List<Object[]> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        List<Object[]> limited = rows.stream().limit(TOP_BOOK_LIMIT).toList();
        Map<Long, Book> books = bookRepository.findAllById(
                        limited.stream().map(row -> ((Number) row[0]).longValue()).toList())
                .stream()
                .collect(Collectors.toMap(Book::getId, Function.identity()));

        return limited.stream()
                .map(row -> {
                    Long bookId = ((Number) row[0]).longValue();
                    Book book = books.get(bookId);
                    return new TopBookStat(bookId,
                            book == null ? "(deleted book)" : book.getTitle(),
                            ((Number) row[1]).longValue());
                })
                .toList();
    }

    private List<CategoryDistribution> buildCategoryDistribution() {
        Map<Long, String> names = categoryRepository.findAll().stream()
                .collect(Collectors.toMap(category -> category.getId(), category -> category.getName()));

        return bookRepository.countByCategory().stream()
                .map(row -> new CategoryDistribution(
                        ((Number) row[0]).longValue(),
                        names.getOrDefault(((Number) row[0]).longValue(), "Uncategorised"),
                        ((Number) row[1]).longValue()))
                .sorted(Comparator.comparingLong(CategoryDistribution::bookCount).reversed()
                        .thenComparing(CategoryDistribution::categoryName))
                .toList();
    }
}
