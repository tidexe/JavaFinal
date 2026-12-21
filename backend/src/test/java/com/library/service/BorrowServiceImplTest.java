package com.library.service;

import com.library.common.BusinessException;
import com.library.common.ErrorCode;
import com.library.common.PageResponse;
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
import com.library.security.UserPrincipal;
import com.library.service.impl.BorrowServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BorrowServiceImplTest {

    private static final ZoneId SERVER_ZONE = ZoneId.of("Asia/Shanghai");

    @Mock
    private ReaderRepository readerRepository;
    @Mock
    private BookRepository bookRepository;
    @Mock
    private BorrowRecordRepository borrowRecordRepository;
    @Mock
    private FineRepository fineRepository;
    @Mock
    private AuditService auditService;

    private LibraryProperties properties;
    private BorrowServiceImpl service;

    @BeforeEach
    void setUp() {
        properties = new LibraryProperties();
        service = new BorrowServiceImpl(readerRepository, bookRepository, borrowRecordRepository,
                fineRepository, auditService, properties);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void borrowDecrementsStockAndSetsThirtyDayDueDate() {
        Reader reader = reader(1L, "R202600001", 5, 1);
        Book book = book(101L, 2, 5, 1);
        when(readerRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(reader));
        when(borrowRecordRepository.countByReaderIdAndStatusIn(eq(1L), anyList())).thenReturn(0L);
        when(bookRepository.findByIdForUpdate(101L)).thenReturn(Optional.of(book));
        when(borrowRecordRepository.saveAndFlush(any(BorrowRecord.class))).thenAnswer(invocation -> {
            BorrowRecord saved = invocation.getArgument(0);
            saved.setId(5001L);
            return saved;
        });

        BorrowRecordResponse response = service.borrow(new BorrowCreateRequest(1L, 101L, null));

        assertEquals(1, book.getAvailableStock());
        assertEquals(5001L, response.id());
        assertEquals(BorrowStatus.BORROWED, response.status());
        assertEquals(0, response.renewCount());
        assertTrue(response.dueDate().isAfter(response.borrowDate()));
        assertEquals(30, java.time.Duration.between(response.borrowDate(), response.dueDate()).toDays());
        assertEquals(0, response.fineAmount().compareTo(new BigDecimal("0.00")));
        assertEquals("Reader 1", response.readerName());
        assertEquals("Book 101", response.bookTitle());
    }

    @Test
    void borrowRejectsQuotaExceeded() {
        Reader reader = reader(1L, "R202600001", 5, 1);
        when(readerRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(reader));
        when(borrowRecordRepository.countByReaderIdAndStatusIn(eq(1L), anyList())).thenReturn(5L);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.borrow(new BorrowCreateRequest(1L, 101L, 20)));

        assertEquals(ErrorCode.BUSINESS_RULE_VIOLATION, ex.getErrorCode());
        verify(bookRepository, never()).findByIdForUpdate(anyLong());
    }

    @Test
    void borrowRejectsOutOfStockBook() {
        Reader reader = reader(1L, "R202600001", 5, 1);
        Book book = book(101L, 0, 3, 1);
        when(readerRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(reader));
        when(borrowRecordRepository.countByReaderIdAndStatusIn(eq(1L), anyList())).thenReturn(0L);
        when(bookRepository.findByIdForUpdate(101L)).thenReturn(Optional.of(book));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.borrow(new BorrowCreateRequest(1L, 101L, null)));

        assertEquals(ErrorCode.CONFLICT, ex.getErrorCode());
        verify(borrowRecordRepository, never()).saveAndFlush(any(BorrowRecord.class));
    }

    @Test
    void borrowRejectsDisabledReaderAndOffShelfBook() {
        Reader reader = reader(1L, "R202600001", 5, 0);
        when(readerRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(reader));

        BusinessException disabled = assertThrows(BusinessException.class,
                () -> service.borrow(new BorrowCreateRequest(1L, 101L, null)));
        assertEquals(ErrorCode.UNPROCESSABLE, disabled.getErrorCode());

        Reader activeReader = reader(2L, "R202600002", 5, 1);
        Book offShelfBook = book(102L, 3, 3, 0);
        when(readerRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(activeReader));
        when(borrowRecordRepository.countByReaderIdAndStatusIn(eq(2L), anyList())).thenReturn(0L);
        when(bookRepository.findByIdForUpdate(102L)).thenReturn(Optional.of(offShelfBook));

        BusinessException offShelf = assertThrows(BusinessException.class,
                () -> service.borrow(new BorrowCreateRequest(2L, 102L, null)));
        assertEquals(ErrorCode.UNPROCESSABLE, offShelf.getErrorCode());
    }

    @Test
    void returnComputesFineAndRestoresStock() {
        LocalDate fourDaysAgo = LocalDate.now(SERVER_ZONE).minusDays(4);
        BorrowRecord record = record(5001L, 1L, 101L, BorrowStatus.BORROWED,
                fourDaysAgo.minusDays(30).atTime(10, 0), fourDaysAgo.atTime(21, 0));
        Book book = book(101L, 2, 5, 1);
        Reader reader = reader(1L, "R202600001", 5, 1);

        when(borrowRecordRepository.findByIdForUpdate(5001L)).thenReturn(Optional.of(record));
        when(bookRepository.findByIdForUpdate(101L)).thenReturn(Optional.of(book));
        when(borrowRecordRepository.save(any(BorrowRecord.class))).thenAnswer(inv -> inv.getArgument(0));
        when(fineRepository.findByBorrowId(5001L)).thenReturn(Optional.empty());
        when(readerRepository.findById(1L)).thenReturn(Optional.of(reader));

        BorrowRecordResponse response = service.returnBook(5001L, new BorrowReturnRequest("Good condition"));

        assertEquals(BorrowStatus.RETURNED, response.status());
        assertEquals(0, response.fineAmount().compareTo(new BigDecimal("2.00")));
        assertEquals(3, book.getAvailableStock());
        assertEquals("Good condition", record.getRemark());

        ArgumentCaptor<Fine> fineCaptor = ArgumentCaptor.forClass(Fine.class);
        verify(fineRepository).save(fineCaptor.capture());
        assertEquals(0, fineCaptor.getValue().getAmount().compareTo(new BigDecimal("2.00")));
        assertEquals(FineStatus.UNPAID, fineCaptor.getValue().getStatus());
        assertEquals(5001L, fineCaptor.getValue().getBorrowId());
    }

    @Test
    void returnRejectsAlreadyReturnedRecord() {
        BorrowRecord record = record(5001L, 1L, 101L, BorrowStatus.RETURNED,
                LocalDateTime.now(SERVER_ZONE).minusDays(10), LocalDateTime.now(SERVER_ZONE).minusDays(1));
        when(borrowRecordRepository.findByIdForUpdate(5001L)).thenReturn(Optional.of(record));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.returnBook(5001L, null));

        assertEquals(ErrorCode.CONFLICT, ex.getErrorCode());
        verify(bookRepository, never()).findByIdForUpdate(anyLong());
    }

    @Test
    void renewExtendsDueDateForOwner() {
        authenticateAs(9L, Role.READER);
        Reader reader = reader(1L, "R202600001", 5, 1);
        BorrowRecord record = record(5001L, 1L, 101L, BorrowStatus.BORROWED,
                LocalDateTime.now(SERVER_ZONE), LocalDateTime.now(SERVER_ZONE).plusDays(10));
        record.setRenewCount(0);
        Book book = book(101L, 2, 5, 1);

        when(borrowRecordRepository.findByIdForUpdate(5001L)).thenReturn(Optional.of(record));
        when(readerRepository.findByUserId(9L)).thenReturn(Optional.of(reader));
        when(borrowRecordRepository.saveAndFlush(any(BorrowRecord.class))).thenAnswer(inv -> inv.getArgument(0));
        when(bookRepository.findAllById(anyList())).thenReturn(List.of(book));
        when(readerRepository.findAllById(anyList())).thenReturn(List.of(reader));

        BorrowRecordResponse response = service.renew(5001L);

        assertEquals(1, response.renewCount());
        assertEquals(40, java.time.Duration.between(response.borrowDate(),
                response.dueDate()).toDays());
    }

    @Test
    void renewRejectsLimitAndOverdueAndReturned() {
        authenticateAs(9L, Role.READER);
        Reader reader = reader(1L, "R202600001", 5, 1);
        BorrowRecord limitReached = record(5001L, 1L, 101L, BorrowStatus.BORROWED,
                LocalDateTime.now(SERVER_ZONE), LocalDateTime.now(SERVER_ZONE).plusDays(5));
        limitReached.setRenewCount(2);
        when(borrowRecordRepository.findByIdForUpdate(5001L)).thenReturn(Optional.of(limitReached));
        when(readerRepository.findByUserId(9L)).thenReturn(Optional.of(reader));

        BusinessException limitEx = assertThrows(BusinessException.class, () -> service.renew(5001L));
        assertEquals(ErrorCode.BUSINESS_RULE_VIOLATION, limitEx.getErrorCode());

        BorrowRecord overdue = record(5002L, 1L, 101L, BorrowStatus.OVERDUE,
                LocalDateTime.now(SERVER_ZONE).minusDays(31), LocalDateTime.now(SERVER_ZONE).minusDays(1));
        when(borrowRecordRepository.findByIdForUpdate(5002L)).thenReturn(Optional.of(overdue));
        BusinessException overdueEx = assertThrows(BusinessException.class, () -> service.renew(5002L));
        assertEquals(ErrorCode.UNPROCESSABLE, overdueEx.getErrorCode());

        BorrowRecord returned = record(5003L, 1L, 101L, BorrowStatus.RETURNED,
                LocalDateTime.now(SERVER_ZONE).minusDays(10), LocalDateTime.now(SERVER_ZONE).minusDays(2));
        when(borrowRecordRepository.findByIdForUpdate(5003L)).thenReturn(Optional.of(returned));
        BusinessException returnedEx = assertThrows(BusinessException.class, () -> service.renew(5003L));
        assertEquals(ErrorCode.CONFLICT, returnedEx.getErrorCode());
    }

    @Test
    void renewRejectsRecordOwnedByAnotherReader() {
        authenticateAs(9L, Role.READER);
        Reader otherReader = reader(2L, "R202600002", 5, 1);
        BorrowRecord record = record(5001L, 1L, 101L, BorrowStatus.BORROWED,
                LocalDateTime.now(SERVER_ZONE), LocalDateTime.now(SERVER_ZONE).plusDays(10));

        when(borrowRecordRepository.findByIdForUpdate(5001L)).thenReturn(Optional.of(record));
        when(readerRepository.findByUserId(9L)).thenReturn(Optional.of(otherReader));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.renew(5001L));
        assertEquals(ErrorCode.FORBIDDEN, ex.getErrorCode());
        verify(borrowRecordRepository, never()).saveAndFlush(any(BorrowRecord.class));
    }

    @Test
    void renewRejectsDisabledReader() {
        authenticateAs(9L, Role.READER);
        Reader disabled = reader(1L, "R202600001", 5, 0);
        BorrowRecord record = record(5001L, 1L, 101L, BorrowStatus.BORROWED,
                LocalDateTime.now(SERVER_ZONE), LocalDateTime.now(SERVER_ZONE).plusDays(10));
        when(borrowRecordRepository.findByIdForUpdate(5001L)).thenReturn(Optional.of(record));
        when(readerRepository.findByUserId(9L)).thenReturn(Optional.of(disabled));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.renew(5001L));
        assertEquals(ErrorCode.UNPROCESSABLE, ex.getErrorCode());

        // A librarian renewing for a disabled reader is blocked too.
        authenticateAs(2L, Role.LIBRARIAN);
        when(readerRepository.findById(1L)).thenReturn(Optional.of(disabled));
        BusinessException staffEx = assertThrows(BusinessException.class, () -> service.renew(5001L));
        assertEquals(ErrorCode.UNPROCESSABLE, staffEx.getErrorCode());
        verify(borrowRecordRepository, never()).saveAndFlush(any(BorrowRecord.class));
    }

    @Test
    void myRecordsAndActiveByReaderReturnScopedData() {
        authenticateAs(9L, Role.READER);
        Reader reader = reader(1L, "R202600001", 5, 1);
        BorrowRecord record = record(5001L, 1L, 101L, BorrowStatus.BORROWED,
                LocalDateTime.now(SERVER_ZONE).minusDays(2), LocalDateTime.now(SERVER_ZONE).plusDays(28));
        Book book = book(101L, 2, 5, 1);
        when(readerRepository.findByUserId(9L)).thenReturn(Optional.of(reader));
        when(borrowRecordRepository.search(eq(1L), eq(null), eq(BorrowStatus.BORROWED), eq(null), eq(null), eq(null),
                any())).thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(record)));
        when(bookRepository.findAllById(anyList())).thenReturn(List.of(book));
        when(readerRepository.findAllById(anyList())).thenReturn(List.of(reader));

        PageResponse<BorrowRecordResponse> page = service.myRecords(BorrowStatus.BORROWED, 1, 10, null);
        assertEquals(1, page.content().size());
        assertEquals("Book 101", page.content().get(0).bookTitle());

        when(borrowRecordRepository.findByReaderIdAndStatusInOrderByDueDateAsc(eq(1L), anyList()))
                .thenReturn(List.of(record));
        List<BorrowRecordResponse> active = service.activeByReader(1L);
        assertEquals(1, active.size());
        assertEquals("Reader 1", active.get(0).readerName());

        when(readerRepository.findByUserId(9L)).thenReturn(Optional.empty());
        assertEquals(ErrorCode.NOT_FOUND,
                assertThrows(BusinessException.class, () -> service.myRecords(null, 1, 10, null)).getErrorCode());
    }

    @Test
    void markOverdueFlagsRecordAndCreatesFine() {
        LocalDate fiveDaysAgo = LocalDate.now(SERVER_ZONE).minusDays(5);
        BorrowRecord record = record(5001L, 1L, 101L, BorrowStatus.BORROWED,
                fiveDaysAgo.minusDays(30).atTime(10, 0), fiveDaysAgo.atTime(21, 0));
        record.setFineAmount(BigDecimal.ZERO.setScale(2));

        when(borrowRecordRepository.findIdsByStatusAndDueDateBefore(eq(BorrowStatus.BORROWED), any(LocalDateTime.class)))
                .thenReturn(List.of(5001L));
        when(borrowRecordRepository.findIdsByStatusAndDueDateBefore(eq(BorrowStatus.OVERDUE), any(LocalDateTime.class)))
                .thenReturn(List.of());
        when(borrowRecordRepository.findByIdForUpdate(5001L)).thenReturn(Optional.of(record));
        when(fineRepository.findByBorrowId(5001L)).thenReturn(Optional.empty());

        int marked = service.markOverdue();

        assertEquals(1, marked);
        assertEquals(BorrowStatus.OVERDUE, record.getStatus());
        assertEquals(0, record.getFineAmount().compareTo(new BigDecimal("2.50")));

        ArgumentCaptor<Fine> captor = ArgumentCaptor.forClass(Fine.class);
        verify(fineRepository).save(captor.capture());
        assertEquals(0, captor.getValue().getAmount().compareTo(new BigDecimal("2.50")));
    }

    @Test
    void markOverdueSkipsRecordsReturnedBeforeTheLockWasAcquired() {
        LocalDate fiveDaysAgo = LocalDate.now(SERVER_ZONE).minusDays(5);
        BorrowRecord returned = record(5002L, 1L, 101L, BorrowStatus.RETURNED,
                fiveDaysAgo.minusDays(30).atTime(10, 0), fiveDaysAgo.atTime(21, 0));
        when(borrowRecordRepository.findIdsByStatusAndDueDateBefore(eq(BorrowStatus.BORROWED), any(LocalDateTime.class)))
                .thenReturn(List.of(5002L));
        when(borrowRecordRepository.findIdsByStatusAndDueDateBefore(eq(BorrowStatus.OVERDUE), any(LocalDateTime.class)))
                .thenReturn(List.of());
        when(borrowRecordRepository.findByIdForUpdate(5002L)).thenReturn(Optional.of(returned));

        assertEquals(0, service.markOverdue());
        assertEquals(BorrowStatus.RETURNED, returned.getStatus());
        verify(fineRepository, never()).save(any(Fine.class));
    }

    private void authenticateAs(Long userId, Role role) {
        UserPrincipal principal = new UserPrincipal(userId, "user" + userId, role);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    private Reader reader(Long id, String cardNo, int maxBorrow, int status) {
        Reader reader = new Reader();
        reader.setId(id);
        reader.setUserId(id);
        reader.setCardNo(cardNo);
        reader.setName("Reader " + id);
        reader.setMaxBorrow(maxBorrow);
        reader.setStatus(status);
        return reader;
    }

    private Book book(Long id, int availableStock, int totalStock, int status) {
        Book book = new Book();
        book.setId(id);
        book.setIsbn("ISBN-" + id);
        book.setTitle("Book " + id);
        book.setAuthor("Author " + id);
        book.setCategoryId(1L);
        book.setAvailableStock(availableStock);
        book.setTotalStock(totalStock);
        book.setStatus(status);
        return book;
    }

    private BorrowRecord record(Long id, Long readerId, Long bookId, BorrowStatus status,
                                LocalDateTime borrowDate, LocalDateTime dueDate) {
        BorrowRecord record = new BorrowRecord();
        record.setId(id);
        record.setReaderId(readerId);
        record.setBookId(bookId);
        record.setStatus(status);
        record.setBorrowDate(borrowDate);
        record.setDueDate(dueDate);
        record.setRenewCount(0);
        record.setFineAmount(BigDecimal.ZERO.setScale(2));
        return record;
    }
}
