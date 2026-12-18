package com.library.service;

import com.library.common.BusinessException;
import com.library.common.ErrorCode;
import com.library.common.PageResponse;
import com.library.dto.borrow.BorrowRecordResponse;
import com.library.dto.reader.ReaderDetailResponse;
import com.library.dto.reader.ReaderResponse;
import com.library.dto.reader.ReaderStatusRequest;
import com.library.dto.reader.ReaderUpdateRequest;
import com.library.entity.Reader;
import com.library.entity.SysUser;
import com.library.entity.enums.BorrowStatus;
import com.library.entity.enums.Role;
import com.library.repository.BorrowRecordRepository;
import com.library.repository.ReaderRepository;
import com.library.repository.SysUserRepository;
import com.library.service.impl.ReaderServiceImpl;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReaderServiceImplTest {

    @Mock
    private ReaderRepository readerRepository;
    @Mock
    private SysUserRepository sysUserRepository;
    @Mock
    private BorrowRecordRepository borrowRecordRepository;
    @Mock
    private BorrowService borrowService;
    @Mock
    private AuditService auditService;

    private ReaderServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ReaderServiceImpl(readerRepository, sysUserRepository, borrowRecordRepository,
                borrowService, auditService);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void searchMapsBorrowingCountsAndAppliesFilters() {
        Reader reader = reader(1L, "R202600001", "Zhang San", 5, 1);
        ArgumentCaptor<Specification<Reader>> specCaptor = ArgumentCaptor.forClass(Specification.class);
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        when(readerRepository.findAll(specCaptor.capture(), pageableCaptor.capture()))
                .thenReturn(new PageImpl<>(List.of(reader)));
        when(borrowRecordRepository.countActiveByReaderIds(any(), any()))
                .thenReturn(List.<Object[]>of(new Object[]{1L, 2L}));

        service.search("zhang", 1, 1, 10, null);

        Root<Reader> root = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Path path = mock(Path.class);
        when(root.get(anyString())).thenReturn(path);
        when(cb.lower(any(Expression.class))).thenReturn(path);
        when(cb.like(any(Expression.class), anyString())).thenReturn(mock(Predicate.class));
        when(cb.coalesce(any(Expression.class), anyString())).thenReturn(path);
        when(cb.equal(any(Expression.class), any(Object.class))).thenReturn(mock(Predicate.class));
        specCaptor.getValue().toPredicate(root, query, cb);
        verify(cb).or(any(Predicate[].class));

        when(readerRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(reader)));
        PageResponse<ReaderResponse> page = service.search(null, null, 1, 10, "name,asc");
        assertEquals(1, page.content().size());
        assertEquals(2L, page.content().get(0).borrowingCount());
        assertEquals("R202600001", page.content().get(0).cardNo());
        assertEquals(1, page.page());
    }

    @Test
    void getReturnsReaderWithActiveBorrows() {
        Reader reader = reader(1L, "R202600001", "Zhang San", 5, 1);
        when(readerRepository.findById(1L)).thenReturn(Optional.of(reader));
        BorrowRecordResponse active = new BorrowRecordResponse(5001L, 1L, "Zhang San", "R202600001",
                101L, "Clean Code", "978", null, null, null, BorrowStatus.BORROWED, 0, 0, null, null);
        when(borrowService.activeByReader(1L)).thenReturn(List.of(active));

        ReaderDetailResponse detail = service.get(1L);
        assertEquals(1L, detail.id());
        assertEquals(1L, detail.borrowingCount());
        assertEquals(1, detail.activeBorrows().size());
        assertEquals("Clean Code", detail.activeBorrows().get(0).bookTitle());
    }

    @Test
    void updateValidatesAndSaves() {
        when(readerRepository.findById(404L)).thenReturn(Optional.empty());
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.update(404L, new ReaderUpdateRequest("Name", null, null, null))).getErrorCode());

        Reader reader = reader(1L, "R202600001", "Zhang San", 5, 1);
        when(readerRepository.findById(1L)).thenReturn(Optional.of(reader));
        assertEquals(ErrorCode.INVALID_PARAMETER, assertThrows(BusinessException.class,
                () -> service.update(1L, new ReaderUpdateRequest("   ", null, null, null))).getErrorCode());

        when(readerRepository.saveAndFlush(any(Reader.class))).thenAnswer(inv -> inv.getArgument(0));
        when(borrowRecordRepository.countByReaderIdAndStatusIn(eq(1L), any())).thenReturn(3L);

        ReaderResponse response = service.update(1L, new ReaderUpdateRequest(" New Name ",
                "new@example.com", " ", 8));
        assertEquals("New Name", response.name());
        assertEquals("new@example.com", response.email());
        assertNull(reader.getPhone());
        assertEquals(8, response.maxBorrow());
        assertEquals(3L, response.borrowingCount());
        verify(auditService).record(eq("READER_UPDATE"), eq("READER"), eq(1L), any());
    }

    @Test
    void updateStatusDisablesLinkedUser() {
        when(readerRepository.findById(404L)).thenReturn(Optional.empty());
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.updateStatus(404L, new ReaderStatusRequest(0))).getErrorCode());

        Reader reader = reader(1L, "R202600001", "Zhang San", 5, 1);
        SysUser user = new SysUser();
        user.setId(3L);
        user.setStatus(1);
        when(readerRepository.findById(1L)).thenReturn(Optional.of(reader));
        when(sysUserRepository.findById(3L)).thenReturn(Optional.of(user));
        when(readerRepository.saveAndFlush(any(Reader.class))).thenAnswer(inv -> inv.getArgument(0));
        when(borrowRecordRepository.countByReaderIdAndStatusIn(eq(1L), any())).thenReturn(0L);

        ReaderResponse response = service.updateStatus(1L, new ReaderStatusRequest(0));
        assertEquals(0, response.status());
        assertEquals(0, user.getStatus());
        verify(sysUserRepository).save(user);
        verify(auditService).record(eq("READER_STATUS"), eq("READER"), eq(1L), any());

        // Reader whose user row is missing still updates.
        when(sysUserRepository.findById(3L)).thenReturn(Optional.empty());
        assertEquals(1, service.updateStatus(1L, new ReaderStatusRequest(1)).status());
    }

    private Reader reader(Long id, String cardNo, String name, int maxBorrow, int status) {
        Reader reader = new Reader();
        reader.setId(id);
        reader.setUserId(3L);
        reader.setCardNo(cardNo);
        reader.setName(name);
        reader.setEmail("zhangsan@example.com");
        reader.setPhone("138");
        reader.setMaxBorrow(maxBorrow);
        reader.setStatus(status);
        return reader;
    }
}
