package com.library.integration;

import com.library.common.BusinessException;
import com.library.common.ErrorCode;
import com.library.dto.auth.LoginRequest;
import com.library.dto.borrow.BorrowCreateRequest;
import com.library.dto.borrow.BorrowRecordResponse;
import com.library.dto.borrow.BorrowReturnRequest;
import com.library.dto.category.CategoryCreateRequest;
import com.library.dto.category.CategoryUpdateRequest;
import com.library.dto.reader.ReaderStatusRequest;
import com.library.entity.Book;
import com.library.entity.BorrowRecord;
import com.library.entity.Fine;
import com.library.entity.Reader;
import com.library.entity.SysUser;
import com.library.entity.enums.BorrowStatus;
import com.library.entity.enums.FineStatus;
import com.library.entity.enums.Role;
import com.library.repository.BookCategoryRepository;
import com.library.repository.BookRepository;
import com.library.repository.BorrowRecordRepository;
import com.library.repository.FineRepository;
import com.library.repository.ReaderRepository;
import com.library.repository.SysUserRepository;
import com.library.security.UserPrincipal;
import com.library.service.AuthService;
import com.library.service.BookService;
import com.library.service.BorrowService;
import com.library.service.CategoryService;
import com.library.service.ReaderService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Service-level integration scenarios against MySQL: renew limits, fines, disabled
 * accounts, catalogue conflicts and return/renew/overdue races.
 */
class CirculationScenariosIT extends AbstractIntegrationTest {

    private static final ZoneId SERVER_ZONE = ZoneId.of("Asia/Shanghai");

    @Autowired
    private BorrowService borrowService;
    @Autowired
    private BookService bookService;
    @Autowired
    private CategoryService categoryService;
    @Autowired
    private ReaderService readerService;
    @Autowired
    private AuthService authService;
    @Autowired
    private BookRepository bookRepository;
    @Autowired
    private BookCategoryRepository categoryRepository;
    @Autowired
    private BorrowRecordRepository borrowRecordRepository;
    @Autowired
    private FineRepository fineRepository;
    @Autowired
    private ReaderRepository readerRepository;
    @Autowired
    private SysUserRepository sysUserRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void renewStopsAtConfiguredLimit() {
        Fixture fixture = fixture(2);
        authenticateAsLibrarian();

        BorrowRecordResponse created = borrowService.borrow(
                new BorrowCreateRequest(fixture.reader.getId(), fixture.book.getId(), 10));
        // MySQL DATETIME rounds fractional seconds, so compare calendar days for the
        // in-memory timestamp and exact values between DB round-trips.
        LocalDate firstDueDate = created.dueDate().toLocalDate();

        BorrowRecordResponse firstRenew = borrowService.renew(created.id());
        assertEquals(1, firstRenew.renewCount());
        assertEquals(firstDueDate.plusDays(30), firstRenew.dueDate().toLocalDate());

        BorrowRecordResponse secondRenew = borrowService.renew(created.id());
        assertEquals(2, secondRenew.renewCount());
        assertEquals(firstRenew.dueDate().plusDays(30), secondRenew.dueDate());

        BusinessException limit = assertThrows(BusinessException.class,
                () -> borrowService.renew(created.id()));
        assertEquals(ErrorCode.BUSINESS_RULE_VIOLATION, limit.getErrorCode());
        assertEquals(2, borrowRecordRepository.findById(created.id()).orElseThrow().getRenewCount());
    }

    @Test
    void returningOverdueBookStoresFineAndRestoresStock() {
        Fixture fixture = fixture(2);
        Book book = bookRepository.findById(fixture.book.getId()).orElseThrow();
        book.setAvailableStock(book.getTotalStock() - 1);
        bookRepository.saveAndFlush(book);

        LocalDateTime due = LocalDate.now(SERVER_ZONE).minusDays(5).atTime(21, 0);
        BorrowRecord overdue = new BorrowRecord();
        overdue.setReaderId(fixture.reader.getId());
        overdue.setBookId(book.getId());
        overdue.setBorrowDate(due.minusDays(30));
        overdue.setDueDate(due);
        overdue.setStatus(BorrowStatus.BORROWED);
        overdue.setRenewCount(0);
        overdue.setFineAmount(BigDecimal.ZERO.setScale(2));
        overdue = borrowRecordRepository.saveAndFlush(overdue);

        BorrowRecordResponse returned = borrowService.returnBook(overdue.getId(),
                new BorrowReturnRequest("  Returned late  "));

        assertEquals(BorrowStatus.RETURNED, returned.status());
        assertNotNull(returned.returnDate());
        assertEquals("Returned late", returned.remark());
        assertEquals(0, returned.fineAmount().compareTo(new BigDecimal("2.50")));

        Fine fine = fineRepository.findByBorrowId(overdue.getId()).orElseThrow();
        assertEquals(0, fine.getAmount().compareTo(new BigDecimal("2.50")));
        assertEquals(FineStatus.UNPAID, fine.getStatus());

        Book reloaded = bookRepository.findById(book.getId()).orElseThrow();
        assertEquals(2, reloaded.getAvailableStock());
    }

    @Test
    void disabledReaderIsBlockedFromLoginBorrowAndRenew() {
        Fixture fixture = fixture(2);
        String username = "disabled_" + UUID.randomUUID().toString().substring(0, 8);
        SysUser user = fixture.user;
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode("Str0ngPassw0rd!"));
        sysUserRepository.saveAndFlush(user);

        BorrowRecordResponse borrow = borrowService.borrow(
                new BorrowCreateRequest(fixture.reader.getId(), fixture.book.getId(), 10));
        readerService.updateStatus(fixture.reader.getId(), new ReaderStatusRequest(0));

        BusinessException login = assertThrows(BusinessException.class,
                () -> authService.login(new LoginRequest(username, "Str0ngPassw0rd!"), "203.0.113.20"));
        assertEquals(ErrorCode.UNPROCESSABLE, login.getErrorCode());

        BusinessException borrowBlocked = assertThrows(BusinessException.class,
                () -> borrowService.borrow(
                        new BorrowCreateRequest(fixture.reader.getId(), fixture.book.getId(), 10)));
        assertEquals(ErrorCode.UNPROCESSABLE, borrowBlocked.getErrorCode());

        authenticateAsLibrarian();
        BusinessException renewBlocked = assertThrows(BusinessException.class,
                () -> borrowService.renew(borrow.id()));
        assertEquals(ErrorCode.UNPROCESSABLE, renewBlocked.getErrorCode());
    }

    @Test
    void categoryCyclesAndDeleteConflictsAreRejected() {
        String code = "C" + UUID.randomUUID().toString().substring(0, 6);
        var root = categoryService.create(new CategoryCreateRequest("Root " + code, code, null, 0));
        var child = categoryService.create(new CategoryCreateRequest("Child " + code, code + "C", root.getId(), 0));

        BusinessException cycle = assertThrows(BusinessException.class,
                () -> categoryService.update(root.getId(),
                        new CategoryUpdateRequest(null, null, child.getId(), null, null)));
        assertEquals(ErrorCode.BUSINESS_RULE_VIOLATION, cycle.getErrorCode());

        Long seedCategoryWithBooks = categoryRepository.findById(3L).orElseThrow().getId();
        BusinessException booksConflict = assertThrows(BusinessException.class,
                () -> categoryService.delete(seedCategoryWithBooks));
        assertEquals(ErrorCode.CONFLICT, booksConflict.getErrorCode());

        Long seedCategoryWithChildren = categoryRepository.findById(1L).orElseThrow().getId();
        BusinessException childrenConflict = assertThrows(BusinessException.class,
                () -> categoryService.delete(seedCategoryWithChildren));
        assertEquals(ErrorCode.CONFLICT, childrenConflict.getErrorCode());
    }

    @Test
    void bookDeleteConflictsWhenBorrowHistoryExists() {
        Fixture fixture = fixture(1);
        borrowService.borrow(new BorrowCreateRequest(fixture.reader.getId(), fixture.book.getId(), 10));

        BusinessException conflict = assertThrows(BusinessException.class,
                () -> bookService.delete(fixture.book.getId()));
        assertEquals(ErrorCode.CONFLICT, conflict.getErrorCode());
        assertTrue(bookRepository.existsById(fixture.book.getId()));
    }

    @Test
    void concurrentReturnAndRenewLeaveConsistentState() throws Exception {
        Fixture fixture = fixture(1);
        BorrowRecordResponse borrowed = borrowService.borrow(
                new BorrowCreateRequest(fixture.reader.getId(), fixture.book.getId(), 10));

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Outcome> returning = pool.submit(() -> {
                ready.countDown();
                start.await(10, TimeUnit.SECONDS);
                try {
                    return Outcome.ok(borrowService.returnBook(borrowed.id(), new BorrowReturnRequest("returned")));
                } catch (BusinessException ex) {
                    return Outcome.failed(ex.getErrorCode());
                }
            });
            Future<Outcome> renewing = pool.submit(() -> {
                authenticateAsLibrarian();
                ready.countDown();
                start.await(10, TimeUnit.SECONDS);
                try {
                    return Outcome.ok(borrowService.renew(borrowed.id()));
                } catch (BusinessException ex) {
                    return Outcome.failed(ex.getErrorCode());
                } finally {
                    SecurityContextHolder.clearContext();
                }
            });
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            Outcome returnResult = returning.get(30, TimeUnit.SECONDS);
            Outcome renewResult = renewing.get(30, TimeUnit.SECONDS);

            assertTrue(returnResult.success, "return must succeed, got " + returnResult.error);
            if (!renewResult.success) {
                assertEquals(ErrorCode.CONFLICT, renewResult.error);
            }
        } finally {
            pool.shutdownNow();
        }

        BorrowRecord reloaded = borrowRecordRepository.findById(borrowed.id()).orElseThrow();
        assertEquals(BorrowStatus.RETURNED, reloaded.getStatus());
        assertNotNull(reloaded.getReturnDate());
        assertTrue(reloaded.getRenewCount() <= 1);
        Book book = bookRepository.findById(fixture.book.getId()).orElseThrow();
        assertEquals(1, book.getAvailableStock(), "stock must be restored exactly once");
    }

    @Test
    void overdueScanRacingReturnNeverResurrectsReturnedRecord() throws Exception {
        Fixture fixture = fixture(1);
        Book book = bookRepository.findById(fixture.book.getId()).orElseThrow();
        book.setAvailableStock(0);
        bookRepository.saveAndFlush(book);

        LocalDateTime due = LocalDate.now(SERVER_ZONE).minusDays(5).atTime(21, 0);
        BorrowRecord overdue = new BorrowRecord();
        overdue.setReaderId(fixture.reader.getId());
        overdue.setBookId(book.getId());
        overdue.setBorrowDate(due.minusDays(30));
        overdue.setDueDate(due);
        overdue.setStatus(BorrowStatus.BORROWED);
        overdue.setRenewCount(0);
        overdue.setFineAmount(BigDecimal.ZERO.setScale(2));
        overdue = borrowRecordRepository.saveAndFlush(overdue);

        Long recordId = overdue.getId();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> scanner = pool.submit(() -> {
                ready.countDown();
                start.await(10, TimeUnit.SECONDS);
                return borrowService.markOverdue();
            });
            Future<BorrowRecordResponse> returning = pool.submit(() -> {
                ready.countDown();
                start.await(10, TimeUnit.SECONDS);
                return borrowService.returnBook(recordId, null);
            });
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            scanner.get(30, TimeUnit.SECONDS);
            returning.get(30, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        BorrowRecord reloaded = borrowRecordRepository.findById(recordId).orElseThrow();
        assertEquals(BorrowStatus.RETURNED, reloaded.getStatus());
        assertEquals(0, reloaded.getFineAmount().compareTo(new BigDecimal("2.50")));
        Fine fine = fineRepository.findByBorrowId(recordId).orElseThrow();
        assertEquals(0, fine.getAmount().compareTo(new BigDecimal("2.50")));
        Book reloadedBook = bookRepository.findById(book.getId()).orElseThrow();
        assertEquals(1, reloadedBook.getAvailableStock());
    }

    private void authenticateAsLibrarian() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new UserPrincipal(2L, "librarian01", Role.LIBRARIAN), null, List.of()));
    }

    private Fixture fixture(int stock) {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        Long categoryId = categoryRepository.findAllByOrderBySortOrderAscIdAsc().get(0).getId();
        Book book = new Book();
        book.setIsbn("SC-" + tag);
        book.setTitle("Scenario Book " + tag);
        book.setAuthor("Test Author");
        book.setCategoryId(categoryId);
        book.setTotalStock(stock);
        book.setAvailableStock(stock);
        book.setStatus(1);
        book = bookRepository.saveAndFlush(book);

        SysUser user = new SysUser();
        user.setUsername("sc_" + tag);
        user.setPasswordHash("not-used");
        user.setRole(Role.READER);
        user.setStatus(1);
        user = sysUserRepository.saveAndFlush(user);

        Reader reader = new Reader();
        reader.setUserId(user.getId());
        reader.setCardNo("SC" + tag);
        reader.setName("Scenario Reader " + tag);
        reader.setMaxBorrow(5);
        reader.setStatus(1);
        reader = readerRepository.saveAndFlush(reader);
        return new Fixture(user, reader, book);
    }

    private record Fixture(SysUser user, Reader reader, Book book) {
    }

    private static final class Outcome {
        final boolean success;
        final Object value;
        final ErrorCode error;

        private Outcome(boolean success, Object value, ErrorCode error) {
            this.success = success;
            this.value = value;
            this.error = error;
        }

        static Outcome ok(Object value) {
            return new Outcome(true, value, null);
        }

        static Outcome failed(ErrorCode error) {
            return new Outcome(false, null, error);
        }
    }
}
