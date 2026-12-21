package com.library.service.impl;

import com.library.common.BusinessException;
import com.library.common.ErrorCode;
import com.library.common.PageResponse;
import com.library.common.SortResolver;
import com.library.dto.book.BookCreateRequest;
import com.library.dto.book.BookDetailResponse;
import com.library.dto.book.BookResponse;
import com.library.dto.book.BookUpdateRequest;
import com.library.entity.Book;
import com.library.entity.BookCategory;
import com.library.repository.BookCategoryRepository;
import com.library.repository.BookRepository;
import com.library.repository.BorrowRecordRepository;
import com.library.service.AuditService;
import com.library.service.BookService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BookServiceImpl implements BookService {

    private final BookRepository bookRepository;
    private final BookCategoryRepository categoryRepository;
    private final BorrowRecordRepository borrowRecordRepository;
    private final AuditService auditService;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<BookResponse> search(String keyword, Long categoryId, Boolean available,
                                             Integer status, int page, int size, String sort) {
        Sort resolvedSort = SortResolver.resolve(sort);
        PageRequest pageRequest = PageRequest.of(page - 1, size, resolvedSort);
        Page<Book> result = bookRepository.findAll(buildSpecification(keyword, categoryId, available, status),
                pageRequest);

        Map<Long, String> categoryNames = loadCategoryNames(result.getContent());
        Page<BookResponse> mapped = result.map(book ->
                toSummary(book, categoryNames.get(book.getCategoryId())));
        return PageResponse.from(mapped);
    }

    @Override
    @Transactional(readOnly = true)
    public BookDetailResponse get(Long id) {
        Book book = findBook(id);
        return toDetail(book, categoryName(book.getCategoryId()));
    }

    @Override
    @Transactional
    public BookResponse create(BookCreateRequest request) {
        String isbn = request.isbn().trim();
        if (bookRepository.existsByIsbn(isbn)) {
            throw new BusinessException(ErrorCode.CONFLICT, "Book with ISBN " + isbn + " already exists");
        }
        ensureCategoryExists(request.categoryId());

        Book book = new Book();
        book.setIsbn(isbn);
        book.setTitle(request.title().trim());
        book.setAuthor(request.author().trim());
        book.setPublisher(trimToNull(request.publisher()));
        book.setPublishDate(request.publishDate());
        book.setCategoryId(request.categoryId());
        book.setTotalStock(request.totalStock());
        book.setAvailableStock(request.totalStock());
        book.setCoverUrl(trimToNull(request.coverUrl()));
        book.setLocation(trimToNull(request.location()));
        book.setDescription(trimToNull(request.description()));
        book.setStatus(request.status() == null ? 1 : request.status());

        Book saved = bookRepository.saveAndFlush(book);
        auditService.record("BOOK_CREATE", "BOOK", saved.getId(),
                Map.of("isbn", saved.getIsbn(), "title", saved.getTitle()));
        return toSummary(saved, categoryName(saved.getCategoryId()));
    }

    @Override
    @Transactional
    public BookResponse update(Long id, BookUpdateRequest request) {
        Book book = findBook(id);

        if (request.isbn() != null) {
            String isbn = request.isbn().trim();
            if (isbn.isEmpty()) {
                throw new BusinessException(ErrorCode.INVALID_PARAMETER, "isbn must not be blank");
            }
            if (!isbn.equals(book.getIsbn()) && bookRepository.existsByIsbnAndIdNot(isbn, id)) {
                throw new BusinessException(ErrorCode.CONFLICT, "Book with ISBN " + isbn + " already exists");
            }
            book.setIsbn(isbn);
        }
        if (request.title() != null) {
            book.setTitle(requireText(request.title(), "title"));
        }
        if (request.author() != null) {
            book.setAuthor(requireText(request.author(), "author"));
        }
        if (request.publisher() != null) {
            book.setPublisher(trimToNull(request.publisher()));
        }
        if (request.publishDate() != null) {
            book.setPublishDate(request.publishDate());
        }
        if (request.coverUrl() != null) {
            book.setCoverUrl(trimToNull(request.coverUrl()));
        }
        if (request.location() != null) {
            book.setLocation(trimToNull(request.location()));
        }
        if (request.description() != null) {
            book.setDescription(trimToNull(request.description()));
        }
        if (request.status() != null) {
            book.setStatus(request.status());
        }
        if (request.categoryId() != null && !request.categoryId().equals(book.getCategoryId())) {
            ensureCategoryExists(request.categoryId());
            book.setCategoryId(request.categoryId());
        }
        if (request.totalStock() != null && !request.totalStock().equals(book.getTotalStock())) {
            int delta = request.totalStock() - book.getTotalStock();
            int newAvailable = book.getAvailableStock() + delta;
            if (newAvailable < 0) {
                throw new BusinessException(ErrorCode.BUSINESS_RULE_VIOLATION,
                        "Stock adjustment would make available stock negative");
            }
            book.setTotalStock(request.totalStock());
            book.setAvailableStock(newAvailable);
        }

        Book saved = bookRepository.saveAndFlush(book);
        auditService.record("BOOK_UPDATE", "BOOK", saved.getId(),
                Map.of("isbn", saved.getIsbn(), "title", saved.getTitle()));
        return toSummary(saved, categoryName(saved.getCategoryId()));
    }

    @Override
    @Transactional
    public void delete(Long id) {
        Book book = findBook(id);
        if (borrowRecordRepository.existsByBookId(id)) {
            throw new BusinessException(ErrorCode.CONFLICT,
                    "Book has borrow records; set status to 0 (off shelf) instead");
        }
        bookRepository.delete(book);
        auditService.record("BOOK_DELETE", "BOOK", id,
                Map.of("isbn", book.getIsbn(), "title", book.getTitle()));
    }

    private Specification<Book> buildSpecification(String keyword, Long categoryId,
                                                   Boolean available, Integer status) {
        Specification<Book> spec = Specification.where(null);

        if (keyword != null && !keyword.isBlank()) {
            String pattern = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("title")), pattern),
                    cb.like(cb.lower(root.get("author")), pattern),
                    cb.like(cb.lower(root.get("isbn")), pattern),
                    cb.like(cb.lower(cb.coalesce(root.get("publisher"), "")), pattern)));
        }
        if (categoryId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("categoryId"), categoryId));
        }
        if (Boolean.TRUE.equals(available)) {
            spec = spec.and((root, query, cb) -> cb.greaterThan(root.get("availableStock"), 0));
        } else if (Boolean.FALSE.equals(available)) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("availableStock"), 0));
        }
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        return spec;
    }

    private Map<Long, String> loadCategoryNames(List<Book> books) {
        List<Long> ids = books.stream()
                .map(Book::getCategoryId)
                .distinct()
                .toList();
        return categoryRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(BookCategory::getId, BookCategory::getName));
    }

    private String categoryName(Long categoryId) {
        return categoryRepository.findById(categoryId)
                .map(BookCategory::getName)
                .orElse(null);
    }

    private Book findBook(Long id) {
        return bookRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Book not found: " + id));
    }

    private void ensureCategoryExists(Long categoryId) {
        if (!categoryRepository.existsById(categoryId)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Category not found: " + categoryId);
        }
    }

    private BookResponse toSummary(Book book, String categoryName) {
        return new BookResponse(
                book.getId(),
                book.getIsbn(),
                book.getTitle(),
                book.getAuthor(),
                book.getPublisher(),
                book.getPublishDate(),
                book.getCategoryId(),
                categoryName,
                book.getTotalStock(),
                book.getAvailableStock(),
                book.getCoverUrl(),
                book.getLocation(),
                book.getStatus());
    }

    private BookDetailResponse toDetail(Book book, String categoryName) {
        return new BookDetailResponse(
                book.getId(),
                book.getIsbn(),
                book.getTitle(),
                book.getAuthor(),
                book.getPublisher(),
                book.getPublishDate(),
                book.getCategoryId(),
                categoryName,
                book.getTotalStock(),
                book.getAvailableStock(),
                book.getCoverUrl(),
                book.getLocation(),
                book.getStatus(),
                book.getDescription());
    }

    private String requireText(String value, String field) {
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_PARAMETER, field + " must not be blank");
        }
        return trimmed;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
