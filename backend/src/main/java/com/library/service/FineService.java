package com.library.service;

import com.library.common.PageResponse;
import com.library.dto.fine.FineResponse;
import com.library.entity.enums.FineStatus;

public interface FineService {

    PageResponse<FineResponse> myFines(FineStatus status, int page, int size, String sort);

    PageResponse<FineResponse> list(FineStatus status, Long readerId, int page, int size, String sort);
}
