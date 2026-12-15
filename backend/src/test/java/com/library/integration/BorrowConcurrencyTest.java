package com.library.integration;

import com.library.common.BusinessException;
import com.library.common.PageResponse;
import com.library.config.LibraryProperties;
import com.library.dto.borrow.BorrowCreateRequest;
import com.library.dto.borrow.BorrowRecordResponse;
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
import com.library.service.BorrowService;
import com.library.service.FineService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Integration tests against the MySQL {@code library_test} schema. Exercises the
 * real row locks, which a mocked unit test cannot cover.
 */
@SpringBootTest
@ActiveProfiles("test")
class BorrowConcurrencyTest {

    private static final ZoneId SERVER_ZONE = ZoneId.of("Asia/Shanghai");

    @Autowired
    private BorrowService borrowService;
    @Autowired
    private FineService fineService;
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
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private LibraryProperties properties;

    @Test
    void concurrentBorrowsNeverExceedStock() throws Exception {
        final int stock = 3;
        final int threads = 10;
        final String tag = UUID.randomUUID().toString().substring(0, 8);

        Long categoryId = categoryRepository.findAllByOrderBySortOrderAscIdAsc().get(0).getId();
        Book book = createBook(tag, categoryId, stock);
        List<SysUser> users = new ArrayList<>();
        List<Reader> readers = new ArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                SysUser user = createUser(tag + i);
                users.add(user);
                readers.add(createReader(user, tag + i));
            }

            CountDownLatch ready = new CountDownLatch(threads);
            CountDownLatch start = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            List<Future<Boolean>> futures = new ArrayList<>();
            try {
                for (Reader reader : readers) {
                    Long readerId = reader.getId();
                    futures.add(pool.submit(() -> {
                        ready.countDown();
                        start.await(10, TimeUnit.SECONDS);
                        try {
                            borrowService.borrow(new BorrowCreateRequest(readerId, book.getId(), null));
                            return true;
                        } catch (BusinessException ex) {
                            return false;
                        }
                    }));
                }
                assertTrue(ready.await(10, TimeUnit.SECONDS), "worker threads did not start");
                start.countDown();

                int successes = 0;
                for (Future<Boolean> future : futures) {
                    if (Boolean.TRUE.equals(future.get(30, TimeUnit.SECONDS))) {
                        successes++;
                    }
                }
                assertEquals(stock, successes, "only as many borrows as copies may succeed");
            } finally {
                pool.shutdownNow();
            }

            Book reloaded = bookRepository.findById(book.getId()).orElseThrow();
            assertEquals(0, reloaded.getAvailableStock());
            assertTrue(reloaded.getAvailableStock() >= 0, "available stock must never go negative");

            Integer activeRecords = jdbcTemplate.queryForObject(
                    "select count(*) from borrow_record where book_id = ? and status in ('BORROWED', 'OVERDUE')",
                    Integer.class, book.getId());
            assertEquals(stock, activeRecords);
        } finally {
            cleanupBook(book.getId(), readers, users);
        }
    }

    @Test
    void overdueScanFlagsRecordAndCreatesFine() {
        final String tag = UUID.randomUUID().toString().substring(0, 8);
        Long categoryId = categoryRepository.findAllByOrderBySortOrderAscIdAsc().get(0).getId();
        Book book = createBook(tag, categoryId, 2);
        SysUser user = createUser(tag);
        Reader reader = createReader(user, tag);

        LocalDateTime dueDate = LocalDate.now(SERVER_ZONE).minusDays(5).atTime(21, 0);
        BorrowRecord record = new BorrowRecord();
        record.setReaderId(reader.getId());
        record.setBookId(book.getId());
        record.setBorrowDate(dueDate.minusDays(properties.getLoanDays()));
        record.setDueDate(dueDate);
        record.setStatus(BorrowStatus.BORROWED);
        record.setRenewCount(0);
        record.setFineAmount(BigDecimal.ZERO.setScale(2));
        BorrowRecord saved = borrowRecordRepository.saveAndFlush(record);

        try {
            borrowService.markOverdue();

            BorrowRecord reloaded = borrowRecordRepository.findById(saved.getId()).orElseThrow();
            assertEquals(BorrowStatus.OVERDUE, reloaded.getStatus());
            assertEquals(0, reloaded.getFineAmount().compareTo(new BigDecimal("2.50")));

            Fine fine = fineRepository.findByBorrowId(saved.getId()).orElse(null);
            assertNotNull(fine, "a fine row should be created for the overdue record");
            assertEquals(0, fine.getAmount().compareTo(new BigDecimal("2.50")));
            assertEquals(FineStatus.UNPAID, fine.getStatus());
        } finally {
            cleanupBook(book.getId(), List.of(reader), List.of(user));
        }
    }

    @Test
    void circulationQueriesAcceptNullFilters() {
        final String tag = UUID.randomUUID().toString().substring(0, 8);
        Long categoryId = categoryRepository.findAllByOrderBySortOrderAscIdAsc().get(0).getId();
        Book book = createBook(tag, categoryId, 2);
        SysUser user = createUser(tag);
        Reader reader = createReader(user, tag);

        BorrowRecord record = new BorrowRecord();
        record.setReaderId(reader.getId());
        record.setBookId(book.getId());
        record.setBorrowDate(LocalDateTime.now(SERVER_ZONE));
        record.setDueDate(LocalDateTime.now(SERVER_ZONE).plusDays(10));
        record.setStatus(BorrowStatus.BORROWED);
        record.setRenewCount(0);
        record.setFineAmount(BigDecimal.ZERO.setScale(2));
        BorrowRecord saved = borrowRecordRepository.saveAndFlush(record);

        try {
            PageResponse<BorrowRecordResponse> all = borrowService.list(
                    null, null, null, null, null, null, 1, 10, null);
            assertTrue(all.content().stream().anyMatch(item -> item.id().equals(saved.getId())));

            PageResponse<BorrowRecordResponse> byKeyword = borrowService.list(
                    null, null, "Test Reader", null, null, null, 1, 10, null);
            assertTrue(byKeyword.content().stream().anyMatch(item -> item.id().equals(saved.getId())));

            PageResponse<BorrowRecordResponse> overdue = borrowService.overdue(1, 10, null);
            assertNotNull(overdue.content());

            assertNotNull(fineService.list(null, null, 1, 10, null).content());
        } finally {
            cleanupBook(book.getId(), List.of(reader), List.of(user));
        }
    }

    private Book createBook(String tag, Long categoryId, int stock) {
        Book book = new Book();
        book.setIsbn("IT-" + tag);
        book.setTitle("Integration Test Book " + tag);
        book.setAuthor("Test Author");
        book.setCategoryId(categoryId);
        book.setTotalStock(stock);
        book.setAvailableStock(stock);
        book.setStatus(1);
        return bookRepository.saveAndFlush(book);
    }

    private SysUser createUser(String suffix) {
        SysUser user = new SysUser();
        user.setUsername("it_" + suffix + "_" + UUID.randomUUID().toString().substring(0, 4));
        user.setPasswordHash("not-used-in-tests");
        user.setRole(Role.READER);
        user.setStatus(1);
        return sysUserRepository.saveAndFlush(user);
    }

    private Reader createReader(SysUser user, String suffix) {
        Reader reader = new Reader();
        reader.setUserId(user.getId());
        reader.setCardNo("R" + suffix + UUID.randomUUID().toString().substring(0, 4));
        reader.setName("Test Reader " + suffix);
        reader.setMaxBorrow(5);
        reader.setStatus(1);
        return readerRepository.saveAndFlush(reader);
    }

    private void cleanupBook(Long bookId, List<Reader> readers, List<SysUser> users) {
        jdbcTemplate.update("delete from fine where borrow_id in "
                + "(select id from borrow_record where book_id = ?)", bookId);
        jdbcTemplate.update("delete from borrow_record where book_id = ?", bookId);
        jdbcTemplate.update("delete from book where id = ?", bookId);
        for (Reader reader : readers) {
            jdbcTemplate.update("delete from reader where id = ?", reader.getId());
        }
        for (SysUser user : users) {
            jdbcTemplate.update("delete from sys_user where id = ?", user.getId());
        }
    }
}
