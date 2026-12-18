package com.library.service;

import com.library.common.BusinessException;
import com.library.common.ErrorCode;
import com.library.dto.auth.LoginRequest;
import com.library.dto.auth.LoginResponse;
import com.library.dto.auth.MeResponse;
import com.library.dto.auth.RegisterRequest;
import com.library.dto.auth.RegisterResponse;
import com.library.entity.Reader;
import com.library.entity.SysUser;
import com.library.entity.enums.BorrowStatus;
import com.library.entity.enums.Role;
import com.library.repository.BorrowRecordRepository;
import com.library.repository.ReaderRepository;
import com.library.repository.SysUserRepository;
import com.library.security.JwtService;
import com.library.security.LoginAttemptService;
import com.library.security.UserPrincipal;
import com.library.service.impl.AuthServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.time.Year;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock
    private SysUserRepository sysUserRepository;
    @Mock
    private ReaderRepository readerRepository;
    @Mock
    private BorrowRecordRepository borrowRecordRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtService jwtService;
    @Mock
    private LoginAttemptService loginAttemptService;
    @Mock
    private AuditService auditService;

    private AuthServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AuthServiceImpl(sysUserRepository, readerRepository, borrowRecordRepository,
                passwordEncoder, jwtService, loginAttemptService, auditService);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void loginSuccessUpdatesLastLoginAndReturnsToken() {
        SysUser user = user(2L, "librarian01", Role.LIBRARIAN, 1);
        when(sysUserRepository.findByUsername("librarian01")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Secret123", "hash")).thenReturn(true);
        when(jwtService.generate(user)).thenReturn("jwt-token");
        when(jwtService.getExpirationSeconds()).thenReturn(7200L);

        LoginResponse response = service.login(new LoginRequest(" librarian01 ", "Secret123"), "127.0.0.1");

        assertEquals("jwt-token", response.token());
        assertEquals("Bearer", response.tokenType());
        assertEquals(7200L, response.expiresIn());
        assertEquals(2L, response.user().id());
        assertEquals(Role.LIBRARIAN, response.user().role());
        assertNotNull(user.getLastLoginAt());
        assertTrue(user.getLastLoginAt().isBefore(LocalDateTime.now().plusMinutes(1)));
        verify(loginAttemptService).checkAllowed("librarian01", "127.0.0.1");
        verify(loginAttemptService).onSuccess("librarian01", "127.0.0.1");
        verify(sysUserRepository).save(user);
        verify(auditService).recordForUser(eq(2L), eq("LOGIN"), eq("USER"), eq(2L), any());
    }

    @Test
    void loginRejectsUnknownUserAndWrongPasswordAndRecordsFailure() {
        when(sysUserRepository.findByUsername("ghost")).thenReturn(Optional.empty());
        BusinessException unknown = assertThrows(BusinessException.class,
                () -> service.login(new LoginRequest("ghost", "whatever"), "1.1.1.1"));
        assertEquals(ErrorCode.BAD_CREDENTIALS, unknown.getErrorCode());
        verify(loginAttemptService).onFailure("ghost", "1.1.1.1");
        verify(auditService).recordForUser(isNull(), eq("LOGIN_FAILED"), eq("USER"), isNull(), any());

        SysUser user = user(3L, "reader2026", Role.READER, 1);
        when(sysUserRepository.findByUsername("reader2026")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "hash")).thenReturn(false);
        BusinessException badPassword = assertThrows(BusinessException.class,
                () -> service.login(new LoginRequest("reader2026", "wrong"), "1.1.1.2"));
        assertEquals(ErrorCode.BAD_CREDENTIALS, badPassword.getErrorCode());
        verify(loginAttemptService).onFailure("reader2026", "1.1.1.2");
        verify(jwtService, never()).generate(any());
    }

    @Test
    void loginRejectsDisabledAccountAndRateLimit() {
        SysUser disabled = user(3L, "reader2026", Role.READER, 0);
        when(sysUserRepository.findByUsername("reader2026")).thenReturn(Optional.of(disabled));
        when(passwordEncoder.matches("Secret123", "hash")).thenReturn(true);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.login(new LoginRequest("reader2026", "Secret123"), "1.1.1.1"));
        assertEquals(ErrorCode.UNPROCESSABLE, ex.getErrorCode());
        verify(jwtService, never()).generate(any());

        doThrow(new BusinessException(ErrorCode.TOO_MANY_REQUESTS, "slow down"))
                .when(loginAttemptService).checkAllowed("limited", "2.2.2.2");
        BusinessException limited = assertThrows(BusinessException.class,
                () -> service.login(new LoginRequest("limited", "Secret123"), "2.2.2.2"));
        assertEquals(ErrorCode.TOO_MANY_REQUESTS, limited.getErrorCode());
    }

    @Test
    void registerRejectsDuplicateUsername() {
        when(sysUserRepository.existsByUsername("reader2026")).thenReturn(true);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.register(new RegisterRequest("reader2026", "Secret123", "Name", null, null), "1.1.1.1"));
        assertEquals(ErrorCode.CONFLICT, ex.getErrorCode());
        verify(sysUserRepository, never()).saveAndFlush(any());
    }

    @Test
    void registerCreatesUserReaderAndCardNumber() {
        when(sysUserRepository.existsByUsername("newreader")).thenReturn(false);
        when(passwordEncoder.encode("Secret123")).thenReturn("encoded");
        when(sysUserRepository.saveAndFlush(any(SysUser.class))).thenAnswer(inv -> {
            SysUser saved = inv.getArgument(0);
            saved.setId(10L);
            return saved;
        });
        when(readerRepository.saveAndFlush(any(Reader.class))).thenAnswer(inv -> {
            Reader saved = inv.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(15L);
            }
            return saved;
        });

        RegisterResponse response = service.register(
                new RegisterRequest(" newreader ", "Secret123", " New Reader ", " new@example.com ", " "),
                "1.1.1.1");

        assertEquals(10L, response.userId());
        assertEquals(15L, response.readerId());
        assertEquals("R" + Year.now(ZoneId.of("Asia/Shanghai")).getValue() + "00015", response.cardNo());
        verify(auditService).recordForUser(eq(10L), eq("REGISTER"), eq("READER"), eq(15L), any());
    }

    @Test
    void registerDefersAuditWriteUntilAfterCommit() {
        when(sysUserRepository.existsByUsername("newreader")).thenReturn(false);
        when(passwordEncoder.encode("Secret123")).thenReturn("encoded");
        when(sysUserRepository.saveAndFlush(any(SysUser.class))).thenAnswer(inv -> {
            SysUser saved = inv.getArgument(0);
            saved.setId(10L);
            return saved;
        });
        when(readerRepository.saveAndFlush(any(Reader.class))).thenAnswer(inv -> {
            Reader saved = inv.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(15L);
            }
            return saved;
        });
        TransactionSynchronizationManager.initSynchronization();

        service.register(new RegisterRequest("newreader", "Secret123", "New Reader", null, null), "1.1.1.1");

        verify(auditService, never()).recordForUser(any(), anyString(), anyString(), any(), any());
        List<TransactionSynchronization> synchronizations = TransactionSynchronizationManager.getSynchronizations();
        assertEquals(1, synchronizations.size());
        synchronizations.forEach(TransactionSynchronization::afterCommit);
        verify(auditService).recordForUser(eq(10L), eq("REGISTER"), eq("READER"), eq(15L),
                eq(Map.of("username", "newreader", "cardNo", "R"
                        + Year.now(ZoneId.of("Asia/Shanghai")).getValue() + "00015")));
    }

    @Test
    void meReturnsReaderInfoOrNullAndRejectsUnknownUser() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new UserPrincipal(3L, "reader2026", Role.READER), null, List.of()));
        SysUser user = user(3L, "reader2026", Role.READER, 1);
        when(sysUserRepository.findById(3L)).thenReturn(Optional.of(user));

        Reader reader = new Reader();
        reader.setId(1L);
        reader.setUserId(3L);
        reader.setCardNo("R202600001");
        reader.setName("Zhang San");
        reader.setEmail("z@example.com");
        reader.setPhone("138");
        reader.setMaxBorrow(5);
        reader.setStatus(1);
        when(readerRepository.findByUserId(3L)).thenReturn(Optional.of(reader));
        when(borrowRecordRepository.countByReaderIdAndStatusIn(eq(1L), anyList())).thenReturn(2L);

        MeResponse me = service.me();
        assertEquals("reader2026", me.username());
        assertNotNull(me.reader());
        assertEquals("R202600001", me.reader().cardNo());
        assertEquals(2L, me.reader().borrowingCount());

        when(readerRepository.findByUserId(3L)).thenReturn(Optional.empty());
        assertNull(service.me().reader());

        when(sysUserRepository.findById(3L)).thenReturn(Optional.empty());
        BusinessException ex = assertThrows(BusinessException.class, () -> service.me());
        assertEquals(ErrorCode.UNAUTHORIZED, ex.getErrorCode());
    }

    private SysUser user(Long id, String username, Role role, int status) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername(username);
        user.setPasswordHash("hash");
        user.setRole(role);
        user.setStatus(status);
        return user;
    }
}
