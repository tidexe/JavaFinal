package com.library.service;

import com.library.common.PageResponse;
import com.library.dto.reader.ReaderDetailResponse;
import com.library.dto.reader.ReaderResponse;
import com.library.dto.reader.ReaderStatusRequest;
import com.library.dto.reader.ReaderUpdateRequest;

public interface ReaderService {

    PageResponse<ReaderResponse> search(String keyword, Integer status, int page, int size, String sort);

    ReaderDetailResponse get(Long id);

    ReaderResponse update(Long id, ReaderUpdateRequest request);

    ReaderResponse updateStatus(Long id, ReaderStatusRequest request);
}
