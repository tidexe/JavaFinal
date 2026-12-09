package com.library.service.impl;

import com.library.common.BusinessException;
import com.library.common.ErrorCode;
import com.library.dto.report.BorrowTrendPoint;
import com.library.dto.report.CategoryDistribution;
import com.library.dto.report.ReportSummaryResponse;
import com.library.dto.report.TopBookStat;
import com.library.entity.Book;
import com.library.entity.BorrowRecord;
import com.library.entity.enums.BorrowStatus;
import com.library.entity.enums.FineStatus;
import com.library.repository.BookCategoryRepository;
import com.library.repository.BookRepository;
import com.library.repository.BorrowRecordRepository;
import com.library.repository.FineRepository;
import com.library.repository.ReaderRepository;
import com.library.service.ReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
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

        List<BorrowRecord> borrowsInRange =
                borrowRecordRepository.findByBorrowDateBetweenOrderByBorrowDateAsc(rangeStart, rangeEnd);
        List<BorrowRecord> returnsInRange =
                borrowRecordRepository.findByReturnDateBetween(rangeStart, rangeEnd);

        return new ReportSummaryResponse(
                totalBooks,
                totalAvailable,
                totalReaders,
                activeBorrows,
                overdueBorrows,
                unpaidFineTotal == null ? BigDecimal.ZERO : unpaidFineTotal,
                buildTrend(start, end, borrowsInRange, returnsInRange),
                buildTopBooks(borrowsInRange),
                buildCategoryDistribution());
    }

    private List<BorrowTrendPoint> buildTrend(LocalDate start, LocalDate end,
                                              List<BorrowRecord> borrowsInRange,
                                              List<BorrowRecord> returnsInRange) {
        Map<LocalDate, long[]> buckets = new LinkedHashMap<>();
        for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(1)) {
            buckets.put(date, new long[2]);
        }
        borrowsInRange.forEach(record -> {
            long[] bucket = buckets.get(record.getBorrowDate().toLocalDate());
            if (bucket != null) {
                bucket[0]++;
            }
        });
        returnsInRange.forEach(record -> {
            long[] bucket = buckets.get(record.getReturnDate().toLocalDate());
            if (bucket != null) {
                bucket[1]++;
            }
        });

        List<BorrowTrendPoint> trend = new ArrayList<>(buckets.size());
        buckets.forEach((date, counts) ->
                trend.add(new BorrowTrendPoint(date, counts[0], counts[1])));
        return trend;
    }

    private List<TopBookStat> buildTopBooks(List<BorrowRecord> borrowsInRange) {
        Map<Long, Long> counts = new HashMap<>();
        borrowsInRange.forEach(record ->
                counts.merge(record.getBookId(), 1L, Long::sum));

        List<Map.Entry<Long, Long>> top = counts.entrySet().stream()
                .sorted(Map.Entry.<Long, Long>comparingByValue(Comparator.reverseOrder())
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(TOP_BOOK_LIMIT)
                .toList();
        if (top.isEmpty()) {
            return List.of();
        }

        Map<Long, Book> books = bookRepository.findAllById(
                        top.stream().map(Map.Entry::getKey).toList())
                .stream()
                .collect(Collectors.toMap(Book::getId, Function.identity()));

        return top.stream()
                .map(entry -> {
                    Book book = books.get(entry.getKey());
                    return new TopBookStat(entry.getKey(),
                            book == null ? "(deleted book)" : book.getTitle(),
                            entry.getValue());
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
