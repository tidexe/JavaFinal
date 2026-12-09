package com.library.repository;

import com.library.entity.Fine;
import com.library.entity.enums.FineStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Optional;

public interface FineRepository extends JpaRepository<Fine, Long> {

    Optional<Fine> findByBorrowId(Long borrowId);

    @Query("select coalesce(sum(f.amount), 0) from Fine f where f.status = :status")
    BigDecimal sumAmountByStatus(@Param("status") FineStatus status);

    /**
     * Fine list filtered by status and (optionally) the reader who owns the borrow.
     */
    @Query("""
            select f from Fine f
            where (:status is null or f.status = :status)
              and (:readerId is null
                   or f.borrowId in (select br.id from BorrowRecord br where br.readerId = :readerId))
            """)
    Page<Fine> search(@Param("status") FineStatus status,
                      @Param("readerId") Long readerId,
                      Pageable pageable);
}
