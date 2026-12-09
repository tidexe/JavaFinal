package com.library.service;

import com.library.common.PageResponse;
import com.library.dto.borrow.BorrowCreateRequest;
import com.library.dto.borrow.BorrowRecordResponse;
import com.library.dto.borrow.BorrowReturnRequest;
import com.library.entity.enums.BorrowStatus;

import java.time.LocalDate;
import java.util.List;

public interface BorrowService {

    BorrowRecordResponse borrow(BorrowCreateRequest request);

    BorrowRecordResponse returnBook(Long id, BorrowReturnRequest request);

    BorrowRecordResponse renew(Long id);

    PageResponse<BorrowRecordResponse> myRecords(BorrowStatus status, int page, int size, String sort);

    PageResponse<BorrowRecordResponse> list(Long readerId, Long bookId, String keyword, BorrowStatus status,
                                            LocalDate borrowDateFrom, LocalDate borrowDateTo,
                                            int page, int size, String sort);

    PageResponse<BorrowRecordResponse> overdue(int page, int size, String sort);

    /** Active loans (BORROWED / OVERDUE) of one reader, ordered by due date. */
    List<BorrowRecordResponse> activeByReader(Long readerId);

    /**
     * Daily job entry point: flag past-due loans as OVERDUE and refresh their fines.
     *
     * @return number of records newly marked OVERDUE
     */
    int markOverdue();
}
