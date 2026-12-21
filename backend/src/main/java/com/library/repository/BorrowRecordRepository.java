package com.library.repository;

import com.library.entity.BorrowRecord;
import com.library.entity.enums.BorrowStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BorrowRecordRepository extends JpaRepository<BorrowRecord, Long> {

    boolean existsByBookId(Long bookId);

    long countByReaderIdAndStatusIn(Long readerId, List<BorrowStatus> statuses);

    long countByStatusIn(Collection<BorrowStatus> statuses);

    /**
     * Records that are flagged OVERDUE or still BORROWED but past their due date.
     */
    @Query("""
            select count(br) from BorrowRecord br
            where br.status = :overdueStatus
               or (br.status = :borrowedStatus and br.dueDate < :now)
            """)
    long countOverdue(@Param("overdueStatus") BorrowStatus overdueStatus,
                      @Param("borrowedStatus") BorrowStatus borrowedStatus,
                      @Param("now") LocalDateTime now);

    /** Active loans per reader, used to show the quota on the reader list. */
    @Query("""
            select br.readerId, count(br) from BorrowRecord br
            where br.status in :statuses and br.readerId in :readerIds
            group by br.readerId
            """)
    List<Object[]> countActiveByReaderIds(@Param("readerIds") Collection<Long> readerIds,
                                          @Param("statuses") Collection<BorrowStatus> statuses);

    List<BorrowRecord> findByReaderIdAndStatusInOrderByDueDateAsc(Long readerId,
                                                                  Collection<BorrowStatus> statuses);

    /** Daily borrow counts in a date range; returns {@code [date, count]} rows. */
    @Query("""
            select function('date', br.borrowDate), count(br) from BorrowRecord br
            where br.borrowDate >= :from and br.borrowDate <= :to
            group by function('date', br.borrowDate)
            """)
    List<Object[]> countBorrowsByDay(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** Daily return counts in a date range; returns {@code [date, count]} rows. */
    @Query("""
            select function('date', br.returnDate), count(br) from BorrowRecord br
            where br.returnDate >= :from and br.returnDate <= :to
            group by function('date', br.returnDate)
            """)
    List<Object[]> countReturnsByDay(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    /** Most-borrowed titles in a date range; returns {@code [bookId, count]} rows. */
    @Query("""
            select br.bookId, count(br) from BorrowRecord br
            where br.borrowDate >= :from and br.borrowDate <= :to
            group by br.bookId
            order by count(br) desc, br.bookId asc
            """)
    List<Object[]> topBorrowedBooks(@Param("from") LocalDateTime from,
                                    @Param("to") LocalDateTime to,
                                    Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select br from BorrowRecord br where br.id = :id")
    Optional<BorrowRecord> findByIdForUpdate(@Param("id") Long id);

    /**
     * Circulation desk search. {@code keyword} is a lower-cased LIKE pattern that
     * matches reader name / card number or book title.
     */
    @Query("""
            select br from BorrowRecord br
            where (:readerId is null or br.readerId = :readerId)
              and (:bookId is null or br.bookId = :bookId)
              and (:status is null or br.status = :status)
              and (:from is null or br.borrowDate >= :from)
              and (:to is null or br.borrowDate <= :to)
              and (:keyword is null
                   or br.readerId in (select r.id from Reader r
                        where lower(r.name) like :keyword or lower(r.cardNo) like :keyword)
                   or br.bookId in (select b.id from Book b where lower(b.title) like :keyword))
            """)
    Page<BorrowRecord> search(@Param("readerId") Long readerId,
                              @Param("bookId") Long bookId,
                              @Param("status") BorrowStatus status,
                              @Param("from") LocalDateTime from,
                              @Param("to") LocalDateTime to,
                              @Param("keyword") String keyword,
                              Pageable pageable);

    @Query("""
            select br from BorrowRecord br
            where br.status = :overdueStatus
               or (br.status = :borrowedStatus and br.dueDate < :now)
            """)
    Page<BorrowRecord> findOverdue(@Param("overdueStatus") BorrowStatus overdueStatus,
                                   @Param("borrowedStatus") BorrowStatus borrowedStatus,
                                   @Param("now") LocalDateTime now,
                                   Pageable pageable);

    /**
     * Ids of records in {@code status} past {@code dueDate}. The overdue scan locks
     * each row by primary key afterwards so it serialises cleanly with returns
     * (locking a secondary-index range while another transaction flips {@code status}
     * deadlocks in InnoDB).
     */
    @Query("""
            select br.id from BorrowRecord br
            where br.status = :status and br.dueDate < :dueDate
            order by br.id asc
            """)
    List<Long> findIdsByStatusAndDueDateBefore(@Param("status") BorrowStatus status,
                                               @Param("dueDate") LocalDateTime dueDate);
}
