package com.library.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.library.entity.OperationLog;
import com.library.entity.enums.Role;
import com.library.repository.OperationLogRepository;
import com.library.security.UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditServiceTest {

    @Mock
    private OperationLogRepository operationLogRepository;

    private AuditService service;

    @BeforeEach
    void setUp() {
        service = new AuditService(operationLogRepository, new ObjectMapper());
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void recordUsesCurrentUserAndRequestIp() {
        UserPrincipal principal = new UserPrincipal(3L, "librarian", Role.LIBRARIAN);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Forwarded-For", "198.51.100.7, 10.0.0.1");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        service.record("BOOK_CREATE", "BOOK", 101L, Map.of("isbn", "978"));

        ArgumentCaptor<OperationLog> captor = ArgumentCaptor.forClass(OperationLog.class);
        verify(operationLogRepository).save(captor.capture());
        OperationLog saved = captor.getValue();
        assertEquals(3L, saved.getUserId());
        assertEquals("BOOK_CREATE", saved.getAction());
        assertEquals("BOOK", saved.getTargetType());
        assertEquals(101L, saved.getTargetId());
        assertEquals("198.51.100.7", saved.getIpAddress());
        assertEquals("{\"isbn\":\"978\"}", saved.getDetail());
    }

    @Test
    void recordWithoutUserOrRequestUsesNulls() {
        service.recordForUser(null, "OVERDUE_SCAN", null, null, null);

        ArgumentCaptor<OperationLog> captor = ArgumentCaptor.forClass(OperationLog.class);
        verify(operationLogRepository).save(captor.capture());
        assertNull(captor.getValue().getUserId());
        assertNull(captor.getValue().getIpAddress());
        assertNull(captor.getValue().getDetail());
    }

    @Test
    void writeFailuresAreSwallowed() {
        when(operationLogRepository.save(any(OperationLog.class))).thenThrow(new RuntimeException("db down"));

        assertDoesNotThrow(() -> service.record("LOGIN", "USER", 1L, Map.of("username", "admin")));
    }
}
