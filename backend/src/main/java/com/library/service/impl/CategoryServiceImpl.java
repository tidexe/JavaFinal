package com.library.service.impl;

import com.library.common.BusinessException;
import com.library.common.ErrorCode;
import com.library.dto.category.CategoryCreateRequest;
import com.library.dto.category.CategoryResponse;
import com.library.dto.category.CategoryUpdateRequest;
import com.library.entity.BookCategory;
import com.library.repository.BookCategoryRepository;
import com.library.repository.BookRepository;
import com.library.service.AuditService;
import com.library.service.CategoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class CategoryServiceImpl implements CategoryService {

    private final BookCategoryRepository categoryRepository;
    private final BookRepository bookRepository;
    private final AuditService auditService;

    @Override
    @Transactional(readOnly = true)
    public List<CategoryResponse> getTree() {
        List<BookCategory> categories = categoryRepository.findAllByOrderBySortOrderAscIdAsc();
        Map<Long, CategoryResponse> nodes = new HashMap<>();
        for (BookCategory category : categories) {
            nodes.put(category.getId(), toResponse(category));
        }

        List<CategoryResponse> roots = new ArrayList<>();
        for (BookCategory category : categories) {
            CategoryResponse node = nodes.get(category.getId());
            CategoryResponse parent = category.getParentId() == null ? null : nodes.get(category.getParentId());
            if (parent == null) {
                roots.add(node);
            } else {
                parent.getChildren().add(node);
            }
        }
        return roots;
    }

    @Override
    @Transactional
    public CategoryResponse create(CategoryCreateRequest request) {
        String code = request.code().trim();
        if (categoryRepository.existsByCode(code)) {
            throw new BusinessException(ErrorCode.CONFLICT, "Category code already exists: " + code);
        }
        ensureParentExists(request.parentId(), null);

        BookCategory category = new BookCategory();
        category.setName(request.name().trim());
        category.setCode(code);
        category.setParentId(request.parentId());
        category.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());

        BookCategory saved = categoryRepository.saveAndFlush(category);
        auditService.record("CATEGORY_CREATE", "CATEGORY", saved.getId(),
                Map.of("name", saved.getName(), "code", saved.getCode()));
        return toResponse(saved);
    }

    @Override
    @Transactional
    public CategoryResponse update(Long id, CategoryUpdateRequest request) {
        BookCategory category = findCategory(id);

        if (request.name() != null) {
            category.setName(requireText(request.name(), "name"));
        }
        if (request.code() != null) {
            String code = request.code().trim();
            if (code.isEmpty()) {
                throw new BusinessException(ErrorCode.INVALID_PARAMETER, "code must not be blank");
            }
            if (!code.equals(category.getCode()) && categoryRepository.existsByCodeAndIdNot(code, id)) {
                throw new BusinessException(ErrorCode.CONFLICT, "Category code already exists: " + code);
            }
            category.setCode(code);
        }
        if (Boolean.TRUE.equals(request.clearParent())) {
            if (request.parentId() != null) {
                throw new BusinessException(ErrorCode.INVALID_PARAMETER,
                        "parentId and clearParent cannot be combined");
            }
            category.setParentId(null);
        } else if (request.parentId() != null) {
            ensureParentExists(request.parentId(), id);
            category.setParentId(request.parentId());
        }
        if (request.sortOrder() != null) {
            category.setSortOrder(request.sortOrder());
        }

        BookCategory saved = categoryRepository.saveAndFlush(category);
        auditService.record("CATEGORY_UPDATE", "CATEGORY", saved.getId(),
                Map.of("name", saved.getName(), "code", saved.getCode()));
        return toResponse(saved);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        BookCategory category = findCategory(id);
        if (bookRepository.existsByCategoryId(id)) {
            throw new BusinessException(ErrorCode.CONFLICT, "Category still has books");
        }
        if (categoryRepository.existsByParentId(id)) {
            throw new BusinessException(ErrorCode.CONFLICT, "Category still has child categories");
        }
        categoryRepository.delete(category);
        auditService.record("CATEGORY_DELETE", "CATEGORY", id,
                Map.of("name", category.getName(), "code", category.getCode()));
    }

    private void ensureParentExists(Long parentId, Long selfId) {
        if (parentId == null) {
            return;
        }
        if (parentId.equals(selfId)) {
            throw new BusinessException(ErrorCode.BUSINESS_RULE_VIOLATION,
                    "A category cannot be its own parent");
        }
        if (!categoryRepository.existsById(parentId)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Parent category not found: " + parentId);
        }
        Set<Long> visited = new HashSet<>();
        Long current = parentId;
        while (current != null) {
            if (current.equals(selfId)) {
                throw new BusinessException(ErrorCode.BUSINESS_RULE_VIOLATION,
                        "Category hierarchy cycle detected");
            }
            if (!visited.add(current)) {
                throw new BusinessException(ErrorCode.BUSINESS_RULE_VIOLATION,
                        "Category hierarchy cycle detected");
            }
            current = categoryRepository.findById(current)
                    .map(BookCategory::getParentId)
                    .orElse(null);
        }
    }

    private BookCategory findCategory(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Category not found: " + id));
    }

    private CategoryResponse toResponse(BookCategory category) {
        CategoryResponse response = new CategoryResponse();
        response.setId(category.getId());
        response.setName(category.getName());
        response.setCode(category.getCode());
        response.setParentId(category.getParentId());
        response.setSortOrder(category.getSortOrder());
        return response;
    }

    private String requireText(String value, String field) {
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_PARAMETER, field + " must not be blank");
        }
        return trimmed;
    }
}
