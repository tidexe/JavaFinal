package com.library.service;

import com.library.common.BusinessException;
import com.library.common.ErrorCode;
import com.library.common.PageResponse;
import com.library.dto.fine.FineResponse;
import com.library.entity.Fine;
import com.library.entity.Reader;
import com.library.entity.enums.FineStatus;
import com.library.entity.enums.Role;
import com.library.repository.FineRepository;
import com.library.repository.ReaderRepository;
import com.library.security.UserPrincipal;
import com.library.service.impl.FineServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FineServiceImplTest {

    @Mock
    private FineRepository fineRepository;
    @Mock
    private ReaderRepository readerRepository;

    private FineServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new FineServiceImpl(fineRepository, readerRepository);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void myFinesUsesCurrentReaderAndMapsPage() {
        authenticateAs(3L);
        Reader reader = new Reader();
        reader.setId(1L);
        reader.setUserId(3L);
        when(readerRepository.findByUserId(3L)).thenReturn(Optional.of(reader));

        Fine fine = new Fine();
        fine.setId(301L);
        fine.setBorrowId(5001L);
        fine.setAmount(new BigDecimal("3.50"));
        fine.setStatus(FineStatus.UNPAID);
        LocalDateTime created = LocalDateTime.of(2027, 1, 10, 2, 0);
        fine.setCreatedAt(created);
        when(fineRepository.search(eq(FineStatus.UNPAID), eq(1L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(fine), PageRequest.of(0, 10), 1));

        PageResponse<FineResponse> page = service.myFines(FineStatus.UNPAID, 1, 10, null);

        assertEquals(1, page.content().size());
        FineResponse item = page.content().get(0);
        assertEquals(301L, item.id());
        assertEquals(5001L, item.borrowId());
        assertEquals(new BigDecimal("3.50"), item.amount());
        assertEquals(FineStatus.UNPAID, item.status());
        assertEquals(created, item.createdAt());
        assertEquals(1, page.page());
        assertEquals(10, page.size());

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(fineRepository).search(eq(FineStatus.UNPAID), eq(1L), pageable.capture());
        assertEquals(0, pageable.getValue().getPageNumber());
        assertEquals("createdAt: DESC", pageable.getValue().getSort().toString());
    }

    @Test
    void myFinesRejectsAccountWithoutReaderProfile() {
        authenticateAs(9L);
        when(readerRepository.findByUserId(9L)).thenReturn(Optional.empty());

        BusinessException ex = assertThrows(BusinessException.class, () -> service.myFines(null, 1, 10, null));
        assertEquals(ErrorCode.NOT_FOUND, ex.getErrorCode());
    }

    @Test
    void listPassesFiltersAndResolvesExplicitSort() {
        when(fineRepository.search(isNull(), eq(12L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(1, 20), 0));

        PageResponse<FineResponse> page = service.list(null, 12L, 2, 20, "amount,asc");

        assertEquals(0, page.totalElements());
        assertEquals(2, page.page());
        assertEquals(20, page.size());
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(fineRepository).search(isNull(), eq(12L), pageable.capture());
        assertEquals(1, pageable.getValue().getPageNumber());
        assertEquals(20, pageable.getValue().getPageSize());
        assertEquals("amount: ASC", pageable.getValue().getSort().toString());
    }

    private void authenticateAs(Long userId) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new UserPrincipal(userId, "user" + userId, Role.READER), null, List.of()));
    }
}
