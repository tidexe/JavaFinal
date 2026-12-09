package com.library.service.impl;

import com.library.common.BusinessException;
import com.library.common.ErrorCode;
import com.library.common.PageResponse;
import com.library.common.SortResolver;
import com.library.dto.borrow.BorrowRecordResponse;
import com.library.dto.reader.ReaderDetailResponse;
import com.library.dto.reader.ReaderResponse;
import com.library.dto.reader.ReaderStatusRequest;
import com.library.dto.reader.ReaderUpdateRequest;
import com.library.entity.Reader;
import com.library.entity.SysUser;
import com.library.entity.enums.BorrowStatus;
import com.library.repository.BorrowRecordRepository;
import com.library.repository.ReaderRepository;
import com.library.repository.SysUserRepository;
import com.library.service.AuditService;
import com.library.service.BorrowService;
import com.library.service.ReaderService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ReaderServiceImpl implements ReaderService {

    private static final List<BorrowStatus> ACTIVE_STATUSES =
            List.of(BorrowStatus.BORROWED, BorrowStatus.OVERDUE);
    private static final Set<String> READER_SORT_FIELDS = Set.of(
            "id", "name", "cardNo", "email", "phone", "maxBorrow", "status", "createdAt", "updatedAt");

    private final ReaderRepository readerRepository;
    private final SysUserRepository sysUserRepository;
    private final BorrowRecordRepository borrowRecordRepository;
    private final BorrowService borrowService;
    private final AuditService auditService;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ReaderResponse> search(String keyword, Integer status, int page, int size, String sort) {
        Sort resolvedSort = SortResolver.resolve(sort, READER_SORT_FIELDS, "createdAt,desc");
        Page<Reader> result = readerRepository.findAll(buildSpecification(keyword, status),
                PageRequest.of(page - 1, size, resolvedSort));

        Map<Long, Long> borrowingCounts = activeCounts(result.getContent());
        List<ReaderResponse> content = result.getContent().stream()
                .map(reader -> toResponse(reader, borrowingCounts.getOrDefault(reader.getId(), 0L)))
                .toList();
        return new PageResponse<>(content, result.getNumber() + 1, result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    @Override
    @Transactional(readOnly = true)
    public ReaderDetailResponse get(Long id) {
        Reader reader = findReader(id);
        List<BorrowRecordResponse> activeBorrows = borrowService.activeByReader(id);
        return new ReaderDetailResponse(
                reader.getId(),
                reader.getCardNo(),
                reader.getName(),
                reader.getEmail(),
                reader.getPhone(),
                reader.getMaxBorrow(),
                reader.getStatus(),
                activeBorrows.size(),
                activeBorrows);
    }

    @Override
    @Transactional
    public ReaderResponse update(Long id, ReaderUpdateRequest request) {
        Reader reader = findReader(id);

        if (request.name() != null) {
            String name = request.name().trim();
            if (name.isEmpty()) {
                throw new BusinessException(ErrorCode.INVALID_PARAMETER, "name must not be blank");
            }
            reader.setName(name);
        }
        if (request.email() != null) {
            reader.setEmail(trimToNull(request.email()));
        }
        if (request.phone() != null) {
            reader.setPhone(trimToNull(request.phone()));
        }
        if (request.maxBorrow() != null) {
            reader.setMaxBorrow(request.maxBorrow());
        }

        Reader saved = readerRepository.saveAndFlush(reader);
        auditService.record("READER_UPDATE", "READER", saved.getId(),
                Map.of("cardNo", saved.getCardNo(), "name", saved.getName()));
        return toResponse(saved, activeCount(saved.getId()));
    }

    @Override
    @Transactional
    public ReaderResponse updateStatus(Long id, ReaderStatusRequest request) {
        Reader reader = findReader(id);
        reader.setStatus(request.status());

        // Disabling a reader must also block the underlying login account.
        SysUser user = sysUserRepository.findById(reader.getUserId()).orElse(null);
        if (user != null) {
            user.setStatus(request.status());
            sysUserRepository.save(user);
        }
        Reader saved = readerRepository.saveAndFlush(reader);

        auditService.record("READER_STATUS", "READER", saved.getId(),
                Map.of("cardNo", saved.getCardNo(), "status", request.status()));
        return toResponse(saved, activeCount(saved.getId()));
    }

    private Specification<Reader> buildSpecification(String keyword, Integer status) {
        Specification<Reader> spec = Specification.where(null);
        if (keyword != null && !keyword.isBlank()) {
            String pattern = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("name")), pattern),
                    cb.like(cb.lower(root.get("cardNo")), pattern),
                    cb.like(cb.lower(cb.coalesce(root.get("phone"), "")), pattern),
                    cb.like(cb.lower(cb.coalesce(root.get("email"), "")), pattern)));
        }
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        return spec;
    }

    private Map<Long, Long> activeCounts(List<Reader> readers) {
        if (readers.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = readers.stream().map(Reader::getId).toList();
        return borrowRecordRepository.countActiveByReaderIds(ids, ACTIVE_STATUSES).stream()
                .collect(Collectors.toMap(
                        row -> ((Number) row[0]).longValue(),
                        row -> ((Number) row[1]).longValue()));
    }

    private long activeCount(Long readerId) {
        return borrowRecordRepository.countByReaderIdAndStatusIn(readerId, ACTIVE_STATUSES);
    }

    private Reader findReader(Long id) {
        return readerRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Reader not found: " + id));
    }

    private ReaderResponse toResponse(Reader reader, long borrowingCount) {
        return new ReaderResponse(
                reader.getId(),
                reader.getCardNo(),
                reader.getName(),
                reader.getEmail(),
                reader.getPhone(),
                reader.getMaxBorrow(),
                reader.getStatus(),
                borrowingCount);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
