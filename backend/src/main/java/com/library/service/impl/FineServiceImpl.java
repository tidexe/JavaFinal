package com.library.service.impl;

import com.library.common.BusinessException;
import com.library.common.ErrorCode;
import com.library.common.PageResponse;
import com.library.common.SortResolver;
import com.library.dto.fine.FineResponse;
import com.library.entity.Fine;
import com.library.entity.Reader;
import com.library.entity.enums.FineStatus;
import com.library.repository.FineRepository;
import com.library.repository.ReaderRepository;
import com.library.security.SecurityUtils;
import com.library.security.UserPrincipal;
import com.library.service.FineService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class FineServiceImpl implements FineService {

    private static final Set<String> FINE_SORT_FIELDS =
            Set.of("id", "amount", "status", "paidAt", "createdAt", "updatedAt");

    private final FineRepository fineRepository;
    private final ReaderRepository readerRepository;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<FineResponse> myFines(FineStatus status, int page, int size, String sort) {
        UserPrincipal principal = SecurityUtils.requireCurrentUser();
        Reader reader = readerRepository.findByUserId(principal.id())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Reader profile not found"));

        Page<Fine> result = fineRepository.search(status, reader.getId(), pageRequest(page, size, sort));
        return toPageResponse(result);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<FineResponse> list(FineStatus status, Long readerId, int page, int size, String sort) {
        Page<Fine> result = fineRepository.search(status, readerId, pageRequest(page, size, sort));
        return toPageResponse(result);
    }

    private PageRequest pageRequest(int page, int size, String sort) {
        Sort resolved = SortResolver.resolve(sort, FINE_SORT_FIELDS, "createdAt,desc");
        return PageRequest.of(page - 1, size, resolved);
    }

    private PageResponse<FineResponse> toPageResponse(Page<Fine> page) {
        List<FineResponse> content = page.getContent().stream()
                .map(fine -> new FineResponse(fine.getId(), fine.getBorrowId(), fine.getAmount(),
                        fine.getStatus(), fine.getPaidAt(), fine.getCreatedAt()))
                .toList();
        return new PageResponse<>(content, page.getNumber() + 1, page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
