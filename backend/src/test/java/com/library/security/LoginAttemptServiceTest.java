package com.library.security;

import com.library.common.BusinessException;
import com.library.common.ErrorCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LoginAttemptServiceTest {

    @Test
    void blocksAfterFiveFailuresAndClearsOnSuccess() {
        LoginAttemptService service = new LoginAttemptService();
        for (int i = 0; i < 5; i++) {
            assertDoesNotThrow(() -> service.checkAllowed("reader", "10.0.0.1"));
            service.onFailure("reader", "10.0.0.1");
        }
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.checkAllowed("reader", "10.0.0.1"));
        assertEquals(ErrorCode.TOO_MANY_REQUESTS, ex.getErrorCode());

        service.onSuccess("reader", "10.0.0.1");
        assertDoesNotThrow(() -> service.checkAllowed("reader", "10.0.0.1"));
    }

    @Test
    void keysAreIsolatedByUsernameAndIpAndCaseInsensitive() {
        LoginAttemptService service = new LoginAttemptService();
        for (int i = 0; i < 5; i++) {
            service.onFailure("Reader", "10.0.0.1");
        }
        assertThrows(BusinessException.class, () -> service.checkAllowed("reader", "10.0.0.1"));
        assertDoesNotThrow(() -> service.checkAllowed("reader", "10.0.0.2"));
        assertDoesNotThrow(() -> service.checkAllowed("other", "10.0.0.1"));
    }
}
