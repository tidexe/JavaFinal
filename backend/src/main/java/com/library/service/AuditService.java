package com.library.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.library.entity.OperationLog;
import com.library.repository.OperationLogRepository;
import com.library.security.ClientIpResolver;
import com.library.security.SecurityUtils;
import com.library.security.UserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Map;

/**
 * Writes an audit trail row for sensitive operations. Failures are swallowed:
 * auditing must never break the business call.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AuditService {

    private final OperationLogRepository operationLogRepository;
    private final ObjectMapper objectMapper;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String action, String targetType, Long targetId, Map<String, Object> detail) {
        Long userId = SecurityUtils.currentUser().map(UserPrincipal::id).orElse(null);
        write(userId, action, targetType, targetId, detail);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordForUser(Long userId, String action, String targetType, Long targetId,
                              Map<String, Object> detail) {
        write(userId, action, targetType, targetId, detail);
    }

    private void write(Long userId, String action, String targetType, Long targetId,
                       Map<String, Object> detail) {
        try {
            OperationLog entry = new OperationLog();
            entry.setUserId(userId);
            entry.setAction(action);
            entry.setTargetType(targetType);
            entry.setTargetId(targetId);
            entry.setIpAddress(currentIp());
            entry.setDetail(detail == null ? null : objectMapper.writeValueAsString(detail));
            operationLogRepository.save(entry);
        } catch (Exception ex) {
            log.warn("Failed to write audit log for action {}", action, ex);
        }
    }

    private String currentIp() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            HttpServletRequest request = attributes.getRequest();
            return ClientIpResolver.resolve(request);
        }
        return null;
    }
}
