package com.library.service.impl;

import com.library.common.BusinessException;
import com.library.common.ErrorCode;
import com.library.dto.auth.LoginRequest;
import com.library.dto.auth.LoginResponse;
import com.library.dto.auth.MeResponse;
import com.library.dto.auth.ReaderInfo;
import com.library.dto.auth.RegisterRequest;
import com.library.dto.auth.RegisterResponse;
import com.library.dto.auth.UserSummary;
import com.library.entity.Reader;
import com.library.entity.SysUser;
import com.library.entity.enums.BorrowStatus;
import com.library.entity.enums.Role;
import com.library.repository.BorrowRecordRepository;
import com.library.repository.ReaderRepository;
import com.library.repository.SysUserRepository;
import com.library.security.JwtService;
import com.library.security.LoginAttemptService;
import com.library.security.SecurityUtils;
import com.library.security.UserPrincipal;
import com.library.service.AuditService;
import com.library.service.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.time.Year;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private static final ZoneId SERVER_ZONE = ZoneId.of("Asia/Shanghai");

    private final SysUserRepository sysUserRepository;
    private final ReaderRepository readerRepository;
    private final BorrowRecordRepository borrowRecordRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LoginAttemptService loginAttemptService;
    private final AuditService auditService;

    @Override
    @Transactional
    public LoginResponse login(LoginRequest request, String clientIp) {
        String username = request.username().trim();
        loginAttemptService.checkAllowed(username, clientIp);

        SysUser user = sysUserRepository.findByUsername(username).orElse(null);
        if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            loginAttemptService.onFailure(username, clientIp);
            auditService.recordForUser(user == null ? null : user.getId(), "LOGIN_FAILED", "USER",
                    user == null ? null : user.getId(), Map.of("username", username));
            throw new BusinessException(ErrorCode.BAD_CREDENTIALS, "Bad credentials");
        }
        if (!Integer.valueOf(1).equals(user.getStatus())) {
            throw new BusinessException(ErrorCode.UNPROCESSABLE, "Account disabled");
        }

        loginAttemptService.onSuccess(username, clientIp);
        user.setLastLoginAt(LocalDateTime.now());
        sysUserRepository.save(user);

        String token = jwtService.generate(user);
        auditService.recordForUser(user.getId(), "LOGIN", "USER", user.getId(),
                Map.of("username", user.getUsername()));

        return new LoginResponse(token, "Bearer", jwtService.getExpirationSeconds(),
                new UserSummary(user.getId(), user.getUsername(), user.getRole()));
    }

    @Override
    @Transactional
    public RegisterResponse register(RegisterRequest request, String clientIp) {
        String username = request.username().trim();
        if (sysUserRepository.existsByUsername(username)) {
            throw new BusinessException(ErrorCode.CONFLICT, "Username already exists: " + username);
        }

        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(Role.READER);
        user.setStatus(1);
        SysUser savedUser = sysUserRepository.saveAndFlush(user);

        Reader reader = new Reader();
        reader.setUserId(savedUser.getId());
        reader.setCardNo("TMP" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        reader.setName(request.name().trim());
        reader.setEmail(trimToNull(request.email()));
        reader.setPhone(trimToNull(request.phone()));
        reader.setMaxBorrow(5);
        reader.setStatus(1);
        Reader savedReader = readerRepository.saveAndFlush(reader);

        String cardNo = String.format("R%d%05d", Year.now(SERVER_ZONE).getValue(), savedReader.getId());
        savedReader.setCardNo(cardNo);
        readerRepository.saveAndFlush(savedReader);

        // The audit row references the new sys_user row, so it must be written after commit;
        // otherwise the REQUIRES_NEW transaction blocks on the uncommitted foreign key.
        Long userId = savedUser.getId();
        Long readerId = savedReader.getId();
        Runnable audit = () -> auditService.recordForUser(userId, "REGISTER", "READER", readerId,
                Map.of("username", username, "cardNo", cardNo));
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    audit.run();
                }
            });
        } else {
            audit.run();
        }

        return new RegisterResponse(savedUser.getId(), savedReader.getId(), cardNo);
    }

    @Override
    @Transactional(readOnly = true)
    public MeResponse me() {
        UserPrincipal principal = SecurityUtils.requireCurrentUser();
        SysUser user = sysUserRepository.findById(principal.id())
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "Unauthorized"));

        ReaderInfo readerInfo = readerRepository.findByUserId(user.getId())
                .map(reader -> new ReaderInfo(
                        reader.getId(),
                        reader.getCardNo(),
                        reader.getName(),
                        reader.getEmail(),
                        reader.getPhone(),
                        reader.getMaxBorrow(),
                        borrowRecordRepository.countByReaderIdAndStatusIn(reader.getId(),
                                List.of(BorrowStatus.BORROWED, BorrowStatus.OVERDUE)),
                        reader.getStatus()))
                .orElse(null);

        return new MeResponse(user.getId(), user.getUsername(), user.getRole(), readerInfo);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
