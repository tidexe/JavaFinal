package com.library.service;

import com.library.common.BusinessException;
import com.library.common.ErrorCode;
import com.library.dto.category.CategoryCreateRequest;
import com.library.dto.category.CategoryResponse;
import com.library.dto.category.CategoryUpdateRequest;
import com.library.entity.BookCategory;
import com.library.repository.BookCategoryRepository;
import com.library.repository.BookRepository;
import com.library.service.impl.CategoryServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CategoryServiceImplTest {

    @Mock
    private BookCategoryRepository categoryRepository;
    @Mock
    private BookRepository bookRepository;
    @Mock
    private AuditService auditService;

    private CategoryServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new CategoryServiceImpl(categoryRepository, bookRepository, auditService);
    }

    @Test
    void getTreeBuildsHierarchy() {
        BookCategory root = category(1L, "CS", "CS", null);
        BookCategory child = category(3L, "Programming", "PROG", 1L);
        BookCategory orphan = category(9L, "Other", "OTHER", 88L);
        when(categoryRepository.findAllByOrderBySortOrderAscIdAsc()).thenReturn(List.of(root, child, orphan));

        List<CategoryResponse> tree = service.getTree();

        assertEquals(2, tree.size());
        CategoryResponse cs = tree.stream().filter(node -> node.getId().equals(1L)).findFirst().orElseThrow();
        assertEquals(1, cs.getChildren().size());
        assertEquals("Programming", cs.getChildren().get(0).getName());
        assertTrue(tree.stream().anyMatch(node -> node.getId().equals(9L)));
    }

    @Test
    void createRejectsDuplicateCodeAndUnknownParentAndCreates() {
        when(categoryRepository.existsByCode("CS")).thenReturn(true);
        BusinessException duplicate = assertThrows(BusinessException.class,
                () -> service.create(new CategoryCreateRequest("CS", "CS", null, 1)));
        assertEquals(ErrorCode.CONFLICT, duplicate.getErrorCode());

        when(categoryRepository.existsByCode("NEW")).thenReturn(false);
        when(categoryRepository.existsById(99L)).thenReturn(false);
        BusinessException missingParent = assertThrows(BusinessException.class,
                () -> service.create(new CategoryCreateRequest("New", "NEW", 99L, null)));
        assertEquals(ErrorCode.NOT_FOUND, missingParent.getErrorCode());

        when(categoryRepository.existsByCode("ROOT")).thenReturn(false);
        when(categoryRepository.saveAndFlush(any(BookCategory.class))).thenAnswer(inv -> {
            BookCategory saved = inv.getArgument(0);
            saved.setId(20L);
            return saved;
        });
        CategoryResponse response = service.create(new CategoryCreateRequest(" Root ", " ROOT ", null, null));
        assertEquals(20L, response.getId());
        assertEquals("Root", response.getName());
        assertEquals("ROOT", response.getCode());
        assertEquals(0, response.getSortOrder());
        verify(auditService).record(eq("CATEGORY_CREATE"), eq("CATEGORY"), eq(20L), any());
    }

    @Test
    void updateHandlesValidationCyclesAndClearingParent() {
        when(categoryRepository.findById(404L)).thenReturn(Optional.empty());
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.update(404L, new CategoryUpdateRequest(null, null, null, null, null))).getErrorCode());

        BookCategory child = category(3L, "Programming", "PROG", 1L);
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(child));

        when(categoryRepository.existsByCodeAndIdNot("CS", 3L)).thenReturn(true);
        assertEquals(ErrorCode.CONFLICT, assertThrows(BusinessException.class,
                () -> service.update(3L, new CategoryUpdateRequest(null, "CS", null, null, null))).getErrorCode());

        assertEquals(ErrorCode.INVALID_PARAMETER, assertThrows(BusinessException.class,
                () -> service.update(3L, new CategoryUpdateRequest(null, " ", null, null, null))).getErrorCode());

        assertEquals(ErrorCode.BUSINESS_RULE_VIOLATION, assertThrows(BusinessException.class,
                () -> service.update(3L, new CategoryUpdateRequest(null, null, 3L, null, null))).getErrorCode());

        when(categoryRepository.existsById(99L)).thenReturn(false);
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.update(3L, new CategoryUpdateRequest(null, null, 99L, null, null))).getErrorCode());

        // Cycle: 3 -> 1? Make parent 5 whose parent is 3.
        BookCategory parent = category(5L, "Sub", "SUB", 3L);
        when(categoryRepository.existsById(5L)).thenReturn(true);
        when(categoryRepository.findById(5L)).thenReturn(Optional.of(parent));
        assertEquals(ErrorCode.BUSINESS_RULE_VIOLATION, assertThrows(BusinessException.class,
                () -> service.update(3L, new CategoryUpdateRequest(null, null, 5L, null, null))).getErrorCode());

        // Combining parentId and clearParent is rejected before any repository touch.
        assertEquals(ErrorCode.INVALID_PARAMETER, assertThrows(BusinessException.class,
                () -> service.update(3L, new CategoryUpdateRequest(null, null, 1L, true, null))).getErrorCode());

        when(categoryRepository.findById(1L)).thenReturn(Optional.of(category(1L, "CS", "CS", null)));
        when(categoryRepository.existsById(1L)).thenReturn(true);
        when(categoryRepository.saveAndFlush(any(BookCategory.class))).thenAnswer(inv -> inv.getArgument(0));

        CategoryResponse moved = service.update(3L, new CategoryUpdateRequest("Java", "JAVA", 1L, null, 7));
        assertEquals("Java", moved.getName());
        assertEquals("JAVA", moved.getCode());
        assertEquals(1L, moved.getParentId());
        assertEquals(7, moved.getSortOrder());

        CategoryResponse cleared = service.update(3L, new CategoryUpdateRequest(null, null, null, true, null));
        assertNull(cleared.getParentId());
        verify(auditService, org.mockito.Mockito.atLeastOnce())
                .record(eq("CATEGORY_UPDATE"), eq("CATEGORY"), eq(3L), any());
    }

    @Test
    void deleteRejectsInUseCategoriesAndDeletesEmptyOnes() {
        when(categoryRepository.findById(404L)).thenReturn(Optional.empty());
        assertEquals(ErrorCode.NOT_FOUND,
                assertThrows(BusinessException.class, () -> service.delete(404L)).getErrorCode());

        BookCategory category = category(3L, "Programming", "PROG", 1L);
        when(categoryRepository.findById(3L)).thenReturn(Optional.of(category));
        when(bookRepository.existsByCategoryId(3L)).thenReturn(true);
        assertEquals(ErrorCode.CONFLICT,
                assertThrows(BusinessException.class, () -> service.delete(3L)).getErrorCode());

        when(bookRepository.existsByCategoryId(3L)).thenReturn(false);
        when(categoryRepository.existsByParentId(3L)).thenReturn(true);
        assertEquals(ErrorCode.CONFLICT,
                assertThrows(BusinessException.class, () -> service.delete(3L)).getErrorCode());
        verify(categoryRepository, never()).delete(any());

        when(categoryRepository.existsByParentId(3L)).thenReturn(false);
        service.delete(3L);
        verify(categoryRepository).delete(category);
        verify(auditService).record(eq("CATEGORY_DELETE"), eq("CATEGORY"), eq(3L), any());
    }

    private BookCategory category(Long id, String name, String code, Long parentId) {
        BookCategory category = new BookCategory();
        category.setId(id);
        category.setName(name);
        category.setCode(code);
        category.setParentId(parentId);
        category.setSortOrder(0);
        return category;
    }
}
