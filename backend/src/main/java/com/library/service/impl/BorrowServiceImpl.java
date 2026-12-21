package com.library.service.impl;

import com.library.common.BusinessException;
import com.library.common.ErrorCode;
import com.library.common.PageResponse;
import com.library.common.SortResolver;
import com.library.config.LibraryProperties;
import com.library.dto.borrow.BorrowCreateRequest;
import com.library.dto.borrow.BorrowRecordResponse;
import com.library.dto.borrow.BorrowReturnRequest;
import com.library.entity.Book;
import com.library.entity.BorrowRecord;
import com.library.entity.Fine;
import com.library.entity.Reader;
import com.library.entity.enums.BorrowStatus;
import com.library.entity.enums.FineStatus;
import com.library.entity.enums.Role;
import com.library.repository.BookRepository;
import com.library.repository.BorrowRecordRepository;
import com.library.repository.FineRepository;
import com.library.repository.ReaderRepository;
import com.library.security.SecurityUtils;
import com.library.security.UserPrincipal;
import com.library.service.AuditService;
import com.library.service.BorrowService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class BorrowServiceImpl implements BorrowService {

    private static final ZoneId SERVER_ZONE = ZoneId.of("Asia/Shanghai");
    private static final List<BorrowStatus> ACTIVE_STATUSES =
            List.of(BorrowStatus.BORROWED, BorrowStatus.OVERDUE);
    private static final Set<String> BORROW_SORT_FIELDS = Set.of(
            "id", "borrowDate", "dueDate", "returnDate", "status",
            "renewCount", "fineAmount", "createdAt", "updatedAt");

    private final ReaderRepository readerRepository;
    private final BookRepository bookRepository;
    private final BorrowRecordRepository borrowRecordRepository;
    private final FineRepository fineRepository;
    private final AuditService auditService;
    private final LibraryProperties properties;

    @Override
    @Transactional
    public BorrowRecordResponse borrow(BorrowCreateRequest request) {
        LocalDateTime now = LocalDateTime.now(SERVER_ZONE);

        // Lock the reader row so concurrent borrows for the same reader cannot both
        // slip past the quota check.
        Reader reader = readerRepository.findByIdForUpdate(request.readerId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND,
                        "Reader not found: " + request.readerId()));
        if (!Integer.valueOf(1).equals(reader.getStatus())) {
            throw new BusinessException(ErrorCode.UNPROCESSABLE, "Reader account is disabled");
        }
        long activeBorrows = borrowRecordRepository.countByReaderIdAndStatusIn(reader.getId(), ACTIVE_STATUSES);
        if (activeBorrows >= reader.getMaxBorrow()) {
            throw new BusinessException(ErrorCode.BUSINESS_RULE_VIOLATION,
                    "Borrow quota exceeded (max " + reader.getMaxBorrow() + " active loans)");
        }

        // Lock the book row before decrementing stock: this is the critical section
        // that keeps available_stock from going negative under concurrent borrows.
        Book book = bookRepository.findByIdForUpdate(request.bookId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND,
                        "Book not found: " + request.bookId()));
        if (!Integer.valueOf(1).equals(book.getStatus())) {
            throw new BusinessException(ErrorCode.UNPROCESSABLE, "Book is off shelf: " + book.getTitle());
        }
        if (book.getAvailableStock() == null || book.getAvailableStock() <= 0) {
            throw new BusinessException(ErrorCode.CONFLICT,
                    "No available copy for ISBN " + book.getIsbn());
        }
        book.setAvailableStock(book.getAvailableStock() - 1);
        bookRepository.save(book);

        int loanDays = request.loanDays() == null ? properties.getLoanDays() : request.loanDays();
        BorrowRecord record = new BorrowRecord();
        record.setReaderId(reader.getId());
        record.setBookId(book.getId());
        record.setBorrowDate(now);
        record.setDueDate(now.plusDays(loanDays));
        record.setStatus(BorrowStatus.BORROWED);
        record.setRenewCount(0);
        record.setFineAmount(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        BorrowRecord saved = borrowRecordRepository.saveAndFlush(record);

        auditService.record("BORROW", "BORROW", saved.getId(), Map.of(
                "readerId", reader.getId(),
                "bookId", book.getId(),
                "dueDate", saved.getDueDate().toString()));
        return toResponse(saved, book, reader, now);
    }

    @Override
    @Transactional
    public BorrowRecordResponse returnBook(Long id, BorrowReturnRequest request) {
        LocalDateTime now = LocalDateTime.now(SERVER_ZONE);
        BorrowRecord record = borrowRecordRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND,
                        "Borrow record not found: " + id));
        if (record.getStatus() == BorrowStatus.RETURNED) {
            throw new BusinessException(ErrorCode.CONFLICT, "Borrow record already returned");
        }

        Book book = bookRepository.findByIdForUpdate(record.getBookId())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND,
                        "Book not found: " + record.getBookId()));

        long overdueDays = daysBetween(record.getDueDate().toLocalDate(), now.toLocalDate());
        BigDecimal fine = calculateFine(overdueDays);

        record.setReturnDate(now);
        record.setStatus(BorrowStatus.RETURNED);
        record.setFineAmount(fine);
        if (request != null && request.remark() != null) {
            record.setRemark(trimToNull(request.remark()));
        }
        BorrowRecord saved = borrowRecordRepository.save(record);

        int restored = Math.min(book.getTotalStock(), book.getAvailableStock() + 1);
        if (restored == book.getAvailableStock()) {
            log.warn("Return would push available stock above total for book {} (available={}, total={})",
                    book.getId(), book.getAvailableStock(), book.getTotalStock());
        }
        book.setAvailableStock(restored);
        bookRepository.save(book);

        if (fine.signum() > 0) {
            upsertFine(record.getId(), fine);
        }

        auditService.record("BORROW_RETURN", "BORROW", record.getId(), Map.of(
                "bookId", book.getId(),
                "overdueDays", overdueDays,
                "fineAmount", fine.toPlainString()));

        Reader reader = readerRepository.findById(record.getReaderId()).orElse(null);
        return toResponse(saved, book, reader, now);
    }

    @Override
    @Transactional
    public BorrowRecordResponse renew(Long id) {
        LocalDateTime now = LocalDateTime.now(SERVER_ZONE);
        BorrowRecord record = borrowRecordRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND,
                        "Borrow record not found: " + id));

        UserPrincipal principal = SecurityUtils.requireCurrentUser();
        Reader reader;
        if (principal.role() == Role.READER) {
            reader = readerRepository.findByUserId(principal.id()).orElse(null);
            if (reader == null || !reader.getId().equals(record.getReaderId())) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "Not the owner of this borrow record");
            }
        } else {
            reader = readerRepository.findById(record.getReaderId()).orElse(null);
        }
        if (reader != null && !Integer.valueOf(1).equals(reader.getStatus())) {
            throw new BusinessException(ErrorCode.UNPROCESSABLE, "Reader account is disabled");
        }

        if (record.getStatus() == BorrowStatus.RETURNED) {
            throw new BusinessException(ErrorCode.CONFLICT, "Borrow record already returned");
        }
        if (record.getStatus() == BorrowStatus.OVERDUE || record.getDueDate().isBefore(now)) {
            throw new BusinessException(ErrorCode.UNPROCESSABLE, "Overdue records cannot be renewed");
        }
        if (record.getRenewCount() >= properties.getMaxRenew()) {
            throw new BusinessException(ErrorCode.BUSINESS_RULE_VIOLATION,
                    "Renew limit reached (max " + properties.getMaxRenew() + ")");
        }

        record.setRenewCount(record.getRenewCount() + 1);
        record.setDueDate(record.getDueDate().plusDays(properties.getLoanDays()));
        BorrowRecord saved = borrowRecordRepository.saveAndFlush(record);

        auditService.record("BORROW_RENEW", "BORROW", record.getId(), Map.of(
                "renewCount", saved.getRenewCount(),
                "dueDate", saved.getDueDate().toString()));

        return toResponses(List.of(saved), now).get(0);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<BorrowRecordResponse> myRecords(BorrowStatus status, int page, int size, String sort) {
        UserPrincipal principal = SecurityUtils.requireCurrentUser();
        Reader reader = readerRepository.findByUserId(principal.id())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Reader profile not found"));

        Sort resolvedSort = SortResolver.resolve(sort, BORROW_SORT_FIELDS, "borrowDate,desc");
        Page<BorrowRecord> result = borrowRecordRepository.search(reader.getId(), null, status,
                null, null, null, PageRequest.of(page - 1, size, resolvedSort));
        return toPageResponse(result);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<BorrowRecordResponse> list(Long readerId, Long bookId, String keyword, BorrowStatus status,
                                                   LocalDate borrowDateFrom, LocalDate borrowDateTo,
                                                   int page, int size, String sort) {
        LocalDateTime from = borrowDateFrom == null ? null : borrowDateFrom.atStartOfDay();
        LocalDateTime to = borrowDateTo == null ? null : borrowDateTo.plusDays(1).atStartOfDay().minusNanos(1);
        String pattern = toLikePattern(keyword);

        Sort resolvedSort = SortResolver.resolve(sort, BORROW_SORT_FIELDS, "borrowDate,desc");
        Page<BorrowRecord> result = borrowRecordRepository.search(readerId, bookId, status, from, to, pattern,
                PageRequest.of(page - 1, size, resolvedSort));
        return toPageResponse(result);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<BorrowRecordResponse> overdue(int page, int size, String sort) {
        LocalDateTime now = LocalDateTime.now(SERVER_ZONE);
        Sort resolvedSort = SortResolver.resolve(sort, BORROW_SORT_FIELDS, "dueDate,asc");
        Page<BorrowRecord> result = borrowRecordRepository.findOverdue(BorrowStatus.OVERDUE, BorrowStatus.BORROWED,
                now, PageRequest.of(page - 1, size, resolvedSort));
        return toPageResponse(result);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BorrowRecordResponse> activeByReader(Long readerId) {
        List<BorrowRecord> records = borrowRecordRepository
                .findByReaderIdAndStatusInOrderByDueDateAsc(readerId, ACTIVE_STATUSES);
        return toResponses(records, LocalDateTime.now(SERVER_ZONE));
    }

    @Override
    @Transactional
    public int markOverdue() {
        LocalDateTime now = LocalDateTime.now(SERVER_ZONE);
        List<Long> candidateIds = new java.util.ArrayList<>();
        candidateIds.addAll(borrowRecordRepository
                .findIdsByStatusAndDueDateBefore(BorrowStatus.BORROWED, now));
        candidateIds.addAll(borrowRecordRepository
                .findIdsByStatusAndDueDateBefore(BorrowStatus.OVERDUE, now));
        candidateIds.sort(Long::compareTo);

        int marked = 0;
        int finesUpdated = 0;
        for (Long id : candidateIds) {
            BorrowRecord record = borrowRecordRepository.findByIdForUpdate(id).orElse(null);
            if (record == null || record.getStatus() == BorrowStatus.RETURNED) {
                continue;
            }
            boolean newlyOverdue = record.getStatus() == BorrowStatus.BORROWED
                    && record.getDueDate() != null
                    && record.getDueDate().isBefore(now);
            if (newlyOverdue) {
                record.setStatus(BorrowStatus.OVERDUE);
                marked++;
            } else if (record.getStatus() != BorrowStatus.OVERDUE) {
                continue;
            }
            refreshFine(record, now);
            finesUpdated++;
        }

        auditService.recordForUser(null, "OVERDUE_SCAN", null, null, Map.of(
                "markedOverdue", marked,
                "finesUpdated", finesUpdated));
        log.info("Overdue scan: {} newly overdue, {} fine rows refreshed", marked, finesUpdated);
        return marked;
    }

    private void refreshFine(BorrowRecord record, LocalDateTime now) {
        long overdueDays = daysBetween(record.getDueDate().toLocalDate(), now.toLocalDate());
        BigDecimal fine = calculateFine(overdueDays);
        record.setFineAmount(fine);
        if (fine.signum() > 0) {
            upsertFine(record.getId(), fine);
        }
    }

    private void upsertFine(Long borrowId, BigDecimal amount) {
        Fine fine = fineRepository.findByBorrowId(borrowId).orElseGet(() -> {
            Fine created = new Fine();
            created.setBorrowId(borrowId);
            created.setStatus(FineStatus.UNPAID);
            return created;
        });
        fine.setAmount(amount);
        fineRepository.save(fine);
    }

    private BigDecimal calculateFine(long overdueDays) {
        if (overdueDays <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return properties.getFinePerDay()
                .multiply(BigDecimal.valueOf(overdueDays))
                .setScale(2, RoundingMode.HALF_UP);
    }

    private long daysBetween(LocalDate from, LocalDate to) {
        return Math.max(0, ChronoUnit.DAYS.between(from, to));
    }

    private PageResponse<BorrowRecordResponse> toPageResponse(Page<BorrowRecord> page) {
        LocalDateTime now = LocalDateTime.now(SERVER_ZONE);
        List<BorrowRecordResponse> content = toResponses(page.getContent(), now);
        return new PageResponse<>(content, page.getNumber() + 1, page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }

    private List<BorrowRecordResponse> toResponses(List<BorrowRecord> records, LocalDateTime now) {
        if (records.isEmpty()) {
            return List.of();
        }
        Map<Long, Book> books = bookRepository
                .findAllById(records.stream().map(BorrowRecord::getBookId).distinct().toList())
                .stream().collect(Collectors.toMap(Book::getId, Function.identity()));
        Map<Long, Reader> readers = readerRepository
                .findAllById(records.stream().map(BorrowRecord::getReaderId).distinct().toList())
                .stream().collect(Collectors.toMap(Reader::getId, Function.identity()));
        return records.stream()
                .map(record -> toResponse(record, books.get(record.getBookId()),
                        readers.get(record.getReaderId()), now))
                .toList();
    }

    private BorrowRecordResponse toResponse(BorrowRecord record, Book book, Reader reader, LocalDateTime now) {
        long overdueDays = 0;
        if (record.getStatus() != BorrowStatus.RETURNED && record.getDueDate() != null) {
            overdueDays = daysBetween(record.getDueDate().toLocalDate(), now.toLocalDate());
        }
        return new BorrowRecordResponse(
                record.getId(),
                record.getReaderId(),
                reader == null ? null : reader.getName(),
                reader == null ? null : reader.getCardNo(),
                record.getBookId(),
                book == null ? null : book.getTitle(),
                book == null ? null : book.getIsbn(),
                record.getBorrowDate(),
                record.getDueDate(),
                record.getReturnDate(),
                record.getStatus(),
                record.getRenewCount(),
                overdueDays,
                record.getFineAmount(),
                record.getRemark());
    }

    private String toLikePattern(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return null;
        }
        return "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
