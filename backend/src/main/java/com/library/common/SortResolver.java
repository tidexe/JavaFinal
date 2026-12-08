package com.library.common;

import org.springframework.data.domain.Sort;

import java.util.Locale;
import java.util.Set;

/**
 * Whitelisted sort parsing for {@code ?sort=field,asc|desc}.
 */
public final class SortResolver {

    private static final Set<String> ALLOWED_FIELDS = Set.of(
            "id", "createdAt", "updatedAt", "title", "author", "publishDate",
            "totalStock", "availableStock", "status");

    private SortResolver() {
    }

    public static Sort resolve(String sort) {
        if (sort == null || sort.isBlank()) {
            return Sort.by(Sort.Direction.DESC, "createdAt");
        }
        String[] parts = sort.split(",");
        if (parts.length > 2) {
            throw new BusinessException(ErrorCode.INVALID_PARAMETER, "Sort must be field,asc|desc");
        }
        String field = parts[0].trim();
        if (!ALLOWED_FIELDS.contains(field)) {
            throw new BusinessException(ErrorCode.INVALID_PARAMETER, "Unsupported sort field: " + field);
        }
        Sort.Direction direction = Sort.Direction.ASC;
        if (parts.length == 2) {
            direction = Sort.Direction.fromOptionalString(parts[1].trim().toUpperCase(Locale.ROOT))
                    .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_PARAMETER,
                            "Sort direction must be asc or desc"));
        }
        return Sort.by(direction, field);
    }
}
