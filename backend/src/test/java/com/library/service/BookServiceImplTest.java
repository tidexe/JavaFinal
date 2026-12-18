package com.library.service;

import com.library.common.BusinessException;
import com.library.common.ErrorCode;
import com.library.common.PageResponse;
import com.library.dto.book.BookCreateRequest;
import com.library.dto.book.BookDetailResponse;
import com.library.dto.book.BookResponse;
import com.library.dto.book.BookUpdateRequest;
import com.library.entity.Book;
import com.library.entity.BookCategory;
import com.library.repository.BookCategoryRepository;
import com.library.repository.BookRepository;
import com.library.repository.BorrowRecordRepository;
import com.library.service.impl.BookServiceImpl;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookServiceImplTest {

    @Mock
    private BookRepository bookRepository;
    @Mock
    private BookCategoryRepository categoryRepository;
    @Mock
    private BorrowRecordRepository borrowRecordRepository;
    @Mock
    private AuditService auditService;

    private BookServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new BookServiceImpl(bookRepository, categoryRepository, borrowRecordRepository, auditService);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void searchMapsCategoryNamesAndAppliesAllFilters() {
        Book book = book(101L, 5, 5, 1);
        when(bookRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(book)));
        BookCategory category = new BookCategory();
        category.setId(3L);
        category.setName("Programming");
        when(categoryRepository.findAllById(List.of(3L))).thenReturn(List.of(category));

        ArgumentCaptor<Specification<Book>> specCaptor = ArgumentCaptor.forClass(Specification.class);
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);

        service.search("clean", 3L, true, 1, 2, 10, "title,asc");
        verify(bookRepository).findAll(specCaptor.capture(), pageableCaptor.capture());
        assertEquals(1, pageableCaptor.getValue().getPageNumber());
        assertEquals(10, pageableCaptor.getValue().getPageSize());
        assertEquals(Sort.by(Sort.Direction.ASC, "title"), pageableCaptor.getValue().getSort());

        Specification<Book> spec = specCaptor.getValue();
        Root<Book> root = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Path path = mock(Path.class);
        when(root.get(anyString())).thenReturn(path);
        when(cb.lower(any(Expression.class))).thenReturn(path);
        when(cb.like(any(Expression.class), anyString())).thenReturn(mock(Predicate.class));
        when(cb.coalesce(any(Expression.class), anyString())).thenReturn(path);
        when(cb.equal(any(Expression.class), any(Object.class))).thenReturn(mock(Predicate.class));
        when(cb.greaterThan(any(Expression.class), any(Comparable.class))).thenReturn(mock(Predicate.class));
        spec.toPredicate(root, query, cb);
        verify(cb).or(any(Predicate[].class));
        verify(cb).greaterThan(any(Expression.class), eq(0));

        when(bookRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(book)));
        PageResponse<BookResponse> response = service.search(null, null, false, null, 1, 10, null);
        assertEquals(1, response.content().size());
        assertEquals("Programming", response.content().get(0).categoryName());
        assertEquals(101L, response.content().get(0).id());
    }

    @Test
    void getReturnsDetailOrNotFound() {
        when(bookRepository.findById(101L)).thenReturn(Optional.of(book(101L, 5, 5, 1)));
        when(bookRepository.findById(404L)).thenReturn(Optional.empty());
        BookCategory category = new BookCategory();
        category.setId(3L);
        category.setName("Programming");
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(category));

        BookDetailResponse detail = service.get(101L);
        assertEquals(101L, detail.id());
        assertEquals("Programming", detail.categoryName());
        assertEquals("978-101", detail.isbn());

        BusinessException ex = assertThrows(BusinessException.class, () -> service.get(404L));
        assertEquals(ErrorCode.NOT_FOUND, ex.getErrorCode());
    }

    @Test
    void createValidatesDuplicateIsbnAndCategoryAndDefaultsStatus() {
        when(bookRepository.existsByIsbn("978-dup")).thenReturn(true);
        assertThrows(BusinessException.class, () -> service.create(createRequest("978-dup", 1L)))
                .getMessage();
        try {
            service.create(createRequest("978-dup", 1L));
        } catch (BusinessException ex) {
            assertEquals(ErrorCode.CONFLICT, ex.getErrorCode());
        }

        when(bookRepository.existsByIsbn("978-new")).thenReturn(false);
        when(categoryRepository.existsById(99L)).thenReturn(false);
        BusinessException missingCategory = assertThrows(BusinessException.class,
                () -> service.create(createRequest("978-new", 99L)));
        assertEquals(ErrorCode.NOT_FOUND, missingCategory.getErrorCode());

        when(categoryRepository.existsById(3L)).thenReturn(true);
        when(bookRepository.saveAndFlush(any(Book.class))).thenAnswer(inv -> {
            Book saved = inv.getArgument(0);
            saved.setId(200L);
            return saved;
        });
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(category(3L, "Programming")));

        BookCreateRequest request = new BookCreateRequest(" 978-new ", " Title ", " Author ", " ",
                LocalDate.of(2020, 1, 1), 3L, 4, " ", " A1 ", " Desc ", null);
        BookResponse response = service.create(request);

        assertEquals(200L, response.id());
        assertEquals("978-new", response.isbn());
        assertEquals("Title", response.title());
        assertEquals(1, response.status());
        assertEquals(4, response.availableStock());
        verify(auditService).record(eq("BOOK_CREATE"), eq("BOOK"), eq(200L), any());
    }

    @Test
    void updateHandlesConflictsBlankFieldsStockDeltaAndSuccess() {
        when(bookRepository.findById(404L)).thenReturn(Optional.empty());
        assertEquals(ErrorCode.NOT_FOUND,
                assertThrows(BusinessException.class, () -> service.update(404L, new BookUpdateRequest(
                        null, null, null, null, null, null, null, null, null, null, null))).getErrorCode());

        Book existing = book(101L, 3, 5, 1);
        when(bookRepository.findById(101L)).thenReturn(Optional.of(existing));
        when(bookRepository.existsByIsbnAndIdNot("978-other", 101L)).thenReturn(true);
        assertEquals(ErrorCode.CONFLICT, assertThrows(BusinessException.class,
                () -> service.update(101L, new BookUpdateRequest("978-other", null, null, null, null,
                        null, null, null, null, null, null))).getErrorCode());

        assertEquals(ErrorCode.INVALID_PARAMETER, assertThrows(BusinessException.class,
                () -> service.update(101L, new BookUpdateRequest(null, "   ", null, null, null,
                        null, null, null, null, null, null))).getErrorCode());

        when(categoryRepository.existsById(99L)).thenReturn(false);
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.update(101L, new BookUpdateRequest(null, null, null, null, null,
                        99L, null, null, null, null, null))).getErrorCode());

        assertEquals(ErrorCode.BUSINESS_RULE_VIOLATION, assertThrows(BusinessException.class,
                () -> service.update(101L, new BookUpdateRequest(null, null, null, null, null,
                        null, 1, null, null, null, null))).getErrorCode());

        when(bookRepository.saveAndFlush(any(Book.class))).thenAnswer(inv -> inv.getArgument(0));
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(category(3L, "Programming")));

        BookResponse updated = service.update(101L, new BookUpdateRequest("978-101b", "New Title", "New Author",
                "Publisher", LocalDate.of(2021, 2, 3), 3L, 7, "/cover.jpg", "B2", "New desc", 0));

        assertEquals("978-101b", updated.isbn());
        assertEquals("New Title", updated.title());
        assertEquals("New Author", updated.author());
        assertEquals("Publisher", updated.publisher());
        assertEquals(7, updated.totalStock());
        assertEquals(5, updated.availableStock());
        assertEquals(0, updated.status());
        assertEquals("/cover.jpg", updated.coverUrl());
        assertEquals("B2", updated.location());
        verify(auditService).record(eq("BOOK_UPDATE"), eq("BOOK"), eq(101L), any());

        when(bookRepository.existsByIsbnAndIdNot("978-101", 101L)).thenReturn(false);
        BookResponse cleared = service.update(101L, new BookUpdateRequest(" 978-101 ", "T", "A", " ",
                null, null, null, " ", " ", " ", 1));
        assertEquals("978-101", cleared.isbn());
        assertNull(cleared.publisher());
        assertNull(cleared.coverUrl());
        assertNull(cleared.location());
    }

    @Test
    void deleteRejectsBooksWithHistoryAndDeletesOthers() {
        when(bookRepository.findById(404L)).thenReturn(Optional.empty());
        assertEquals(ErrorCode.NOT_FOUND,
                assertThrows(BusinessException.class, () -> service.delete(404L)).getErrorCode());

        Book book = book(101L, 5, 5, 1);
        when(bookRepository.findById(101L)).thenReturn(Optional.of(book));
        when(borrowRecordRepository.existsByBookId(101L)).thenReturn(true);
        assertEquals(ErrorCode.CONFLICT,
                assertThrows(BusinessException.class, () -> service.delete(101L)).getErrorCode());
        verify(bookRepository, never()).delete(any(Book.class));

        when(borrowRecordRepository.existsByBookId(102L)).thenReturn(false);
        Book other = book(102L, 5, 5, 1);
        when(bookRepository.findById(102L)).thenReturn(Optional.of(other));
        service.delete(102L);
        verify(bookRepository).delete(other);
        verify(auditService).record(eq("BOOK_DELETE"), eq("BOOK"), eq(102L), any());
    }

    private BookCreateRequest createRequest(String isbn, Long categoryId) {
        return new BookCreateRequest(isbn, "Title", "Author", null, null, categoryId, 2,
                null, null, null, null);
    }

    private Book book(Long id, int available, int total, int status) {
        Book book = new Book();
        book.setId(id);
        book.setIsbn("978-" + id);
        book.setTitle("Book " + id);
        book.setAuthor("Author " + id);
        book.setCategoryId(3L);
        book.setAvailableStock(available);
        book.setTotalStock(total);
        book.setStatus(status);
        book.setDescription("Description " + id);
        return book;
    }

    private BookCategory category(Long id, String name) {
        BookCategory category = new BookCategory();
        category.setId(id);
        category.setName(name);
        return category;
    }
}
