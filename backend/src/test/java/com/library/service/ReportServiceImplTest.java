package com.library.service;

import com.library.common.BusinessException;
import com.library.common.ErrorCode;
import com.library.dto.report.BorrowTrendPoint;
import com.library.dto.report.CategoryDistribution;
import com.library.dto.report.ReportSummaryResponse;
import com.library.dto.report.TopBookStat;
import com.library.entity.Book;
import com.library.entity.BookCategory;
import com.library.entity.enums.BorrowStatus;
import com.library.entity.enums.FineStatus;
import com.library.repository.BookCategoryRepository;
import com.library.repository.BookRepository;
import com.library.repository.BorrowRecordRepository;
import com.library.repository.FineRepository;
import com.library.repository.ReaderRepository;
import com.library.service.impl.ReportServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportServiceImplTest {

    @Mock
    private BookRepository bookRepository;
    @Mock
    private BookCategoryRepository categoryRepository;
    @Mock
    private ReaderRepository readerRepository;
    @Mock
    private BorrowRecordRepository borrowRecordRepository;
    @Mock
    private FineRepository fineRepository;

    private ReportServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ReportServiceImpl(bookRepository, categoryRepository, readerRepository,
                borrowRecordRepository, fineRepository);
    }

    @Test
    void summaryAggregatesTotalsTrendTopBooksAndCategories() {
        LocalDate from = LocalDate.of(2026, 12, 1);
        LocalDate to = LocalDate.of(2026, 12, 3);
        when(bookRepository.count()).thenReturn(1240L);
        when(bookRepository.sumAvailableStock()).thenReturn(932L);
        when(readerRepository.count()).thenReturn(318L);
        when(borrowRecordRepository.countByStatusIn(any())).thenReturn(96L);
        when(borrowRecordRepository.countOverdue(eq(BorrowStatus.OVERDUE), eq(BorrowStatus.BORROWED), any()))
                .thenReturn(7L);
        when(fineRepository.sumAmountByStatus(FineStatus.UNPAID)).thenReturn(new BigDecimal("42.50"));

        when(borrowRecordRepository.countBorrowsByDay(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.<Object[]>of(
                        new Object[]{Date.valueOf("2026-12-01"), 12L},
                        new Object[]{LocalDate.of(2026, 12, 3), 4L},
                        new Object[]{"2026-12-02", 2L},
                        new Object[]{null, 99L}));
        when(borrowRecordRepository.countReturnsByDay(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.<Object[]>of(
                        new Object[]{LocalDateTime.of(2026, 12, 1, 10, 0), 9L}));

        when(borrowRecordRepository.topBorrowedBooks(any(LocalDateTime.class), any(LocalDateTime.class), any(Pageable.class)))
                .thenReturn(List.<Object[]>of(
                        new Object[]{101L, 34L},
                        new Object[]{999L, 5L}));
        Book book = new Book();
        book.setId(101L);
        book.setTitle("Clean Code");
        when(bookRepository.findAllById(List.of(101L, 999L))).thenReturn(List.of(book));

        BookCategory programming = new BookCategory();
        programming.setId(3L);
        programming.setName("Programming");
        BookCategory literature = new BookCategory();
        literature.setId(2L);
        literature.setName("Literature");
        when(categoryRepository.findAll()).thenReturn(List.of(programming, literature));
        when(bookRepository.countByCategory()).thenReturn(List.<Object[]>of(
                new Object[]{3L, 210L},
                new Object[]{99L, 4L},
                new Object[]{3L, 10L}));

        ReportSummaryResponse summary = service.summary(from, to);

        assertEquals(1240L, summary.totalBooks());
        assertEquals(932L, summary.totalAvailable());
        assertEquals(318L, summary.totalReaders());
        assertEquals(96L, summary.activeBorrows());
        assertEquals(7L, summary.overdueBorrows());
        assertEquals(new BigDecimal("42.50"), summary.unpaidFineTotal());

        List<BorrowTrendPoint> trend = summary.borrowTrend();
        assertEquals(3, trend.size());
        assertEquals(new BorrowTrendPoint(LocalDate.of(2026, 12, 1), 12L, 9L), trend.get(0));
        assertEquals(new BorrowTrendPoint(LocalDate.of(2026, 12, 2), 2L, 0L), trend.get(1));
        assertEquals(new BorrowTrendPoint(LocalDate.of(2026, 12, 3), 4L, 0L), trend.get(2));

        List<TopBookStat> topBooks = summary.topBooks();
        assertEquals(2, topBooks.size());
        assertEquals(new TopBookStat(101L, "Clean Code", 34L), topBooks.get(0));
        assertEquals(new TopBookStat(999L, "(deleted book)", 5L), topBooks.get(1));

        List<CategoryDistribution> categories = summary.categoryDistribution();
        assertEquals(3, categories.size());
        assertEquals("Programming", categories.get(0).categoryName());
        assertEquals(210L, categories.get(0).bookCount());
        assertEquals("Programming", categories.get(1).categoryName());
        assertEquals(10L, categories.get(1).bookCount());
        assertEquals("Uncategorised", categories.get(2).categoryName());
        assertEquals(4L, categories.get(2).bookCount());

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(borrowRecordRepository).topBorrowedBooks(any(LocalDateTime.class), any(LocalDateTime.class),
                pageable.capture());
        assertEquals(PageRequest.of(0, 5), pageable.getValue());
    }

    @Test
    void summaryDefaultsToLastThirtyDaysAndHandlesMissingFines() {
        when(fineRepository.sumAmountByStatus(FineStatus.UNPAID)).thenReturn(null);
        when(borrowRecordRepository.countBorrowsByDay(any(), any())).thenReturn(List.of());
        when(borrowRecordRepository.countReturnsByDay(any(), any())).thenReturn(List.of());
        when(borrowRecordRepository.topBorrowedBooks(any(), any(), any())).thenReturn(List.of());
        when(categoryRepository.findAll()).thenReturn(List.of());
        when(bookRepository.countByCategory()).thenReturn(List.of());

        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Shanghai"));
        ReportSummaryResponse summary = service.summary(null, null);

        assertEquals(30, summary.borrowTrend().size());
        assertEquals(today.minusDays(29), summary.borrowTrend().get(0).date());
        assertEquals(today, summary.borrowTrend().get(29).date());
        assertEquals(BigDecimal.ZERO, summary.unpaidFineTotal());
        assertTrue(summary.topBooks().isEmpty());
        assertTrue(summary.categoryDistribution().isEmpty());
    }

    @Test
    void summaryRejectsInvalidAndOversizedRanges() {
        BusinessException reversed = assertThrows(BusinessException.class,
                () -> service.summary(LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 1)));
        assertEquals(ErrorCode.INVALID_PARAMETER, reversed.getErrorCode());

        BusinessException tooLong = assertThrows(BusinessException.class,
                () -> service.summary(LocalDate.of(2025, 1, 1), LocalDate.of(2026, 12, 31)));
        assertEquals(ErrorCode.INVALID_PARAMETER, tooLong.getErrorCode());

        BusinessException boundaryOk = assertThrows(BusinessException.class,
                () -> service.summary(LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 2)));
        assertEquals(ErrorCode.INVALID_PARAMETER, boundaryOk.getErrorCode());
    }
}
