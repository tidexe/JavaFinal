package com.library.common;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SortResolverTest {

    @Test
    void resolvesDefaultAndExplicitSort() {
        Sort defaultSort = SortResolver.resolve(null);
        assertEquals(Sort.by(Sort.Direction.DESC, "createdAt"), defaultSort);

        Sort explicit = SortResolver.resolve("title,asc");
        assertEquals(Sort.by(Sort.Direction.ASC, "title"), explicit);

        Sort custom = SortResolver.resolve("", Set.of("dueDate"), "dueDate,asc");
        assertEquals(Sort.by(Sort.Direction.ASC, "dueDate"), custom);
    }

    @Test
    void rejectsUnknownFieldsBadDirectionsAndMalformedInput() {
        BusinessException unknown = assertThrows(BusinessException.class,
                () -> SortResolver.resolve("password,asc"));
        assertEquals(ErrorCode.INVALID_PARAMETER, unknown.getErrorCode());

        assertEquals(ErrorCode.INVALID_PARAMETER,
                assertThrows(BusinessException.class, () -> SortResolver.resolve("title,sideways")).getErrorCode());
        assertEquals(ErrorCode.INVALID_PARAMETER,
                assertThrows(BusinessException.class, () -> SortResolver.resolve("title,asc,extra")).getErrorCode());
        assertEquals(ErrorCode.INVALID_PARAMETER,
                assertThrows(BusinessException.class,
                        () -> SortResolver.resolve("title,asc", Set.of("id"), "id,asc")).getErrorCode());
    }
}
