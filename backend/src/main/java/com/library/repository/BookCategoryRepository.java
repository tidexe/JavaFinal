package com.library.repository;

import com.library.entity.BookCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BookCategoryRepository extends JpaRepository<BookCategory, Long> {

    boolean existsByCode(String code);

    boolean existsByCodeAndIdNot(String code, Long id);

    boolean existsByParentId(Long parentId);

    List<BookCategory> findAllByOrderBySortOrderAscIdAsc();
}
