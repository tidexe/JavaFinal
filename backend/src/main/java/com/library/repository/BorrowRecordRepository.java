package com.library.repository;

import com.library.entity.BorrowRecord;
import com.library.entity.enums.BorrowStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BorrowRecordRepository extends JpaRepository<BorrowRecord, Long> {

    boolean existsByBookId(Long bookId);

    long countByReaderIdAndStatusIn(Long readerId, List<BorrowStatus> statuses);
}
