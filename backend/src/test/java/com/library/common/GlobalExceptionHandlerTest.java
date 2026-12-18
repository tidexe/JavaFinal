package com.library.common;

import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.lang.reflect.Method;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void businessExceptionUsesItsStatusCodeAndMessage() {
        ResponseEntity<ApiResponse<Void>> response = handler.handleBusiness(
                new BusinessException(ErrorCode.CONFLICT, "Duplicate ISBN"));

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(40900, response.getBody().code());
        assertEquals("Duplicate ISBN", response.getBody().message());
    }

    @Test
    void validationAndConstraintErrorsBecome40001() throws Exception {
        Method method = Dummy.class.getDeclaredMethod("submit", Object.class);
        org.springframework.core.MethodParameter parameter =
                new org.springframework.core.MethodParameter(method, 0);
        org.springframework.validation.BeanPropertyBindingResult bindingResult =
                new org.springframework.validation.BeanPropertyBindingResult(new Object(), "request");
        bindingResult.addError(new org.springframework.validation.FieldError(
                "request", "title", "must not be blank"));
        MethodArgumentNotValidException validationEx = new MethodArgumentNotValidException(parameter, bindingResult);

        ResponseEntity<ApiResponse<Void>> validation = handler.handleValidation(validationEx);
        assertEquals(HttpStatus.BAD_REQUEST, validation.getStatusCode());
        assertEquals(40001, validation.getBody().code());
        assertEquals("title: must not be blank", validation.getBody().message());

        ResponseEntity<ApiResponse<Void>> unreadable = handler.handleUnreadable(
                new HttpMessageNotReadableException("bad json"));
        assertEquals(40001, unreadable.getBody().code());

        ResponseEntity<ApiResponse<Void>> mismatch = handler.handleUnreadable(
                new MethodArgumentTypeMismatchException("abc", Long.class, "id", null, new IllegalArgumentException()));
        assertEquals(40001, mismatch.getBody().code());

        ResponseEntity<ApiResponse<Void>> missing = handler.handleMissingParameter(
                new MissingServletRequestParameterException("status", "int"));
        assertEquals(40001, missing.getBody().code());
        assertEquals("Missing required parameter: status", missing.getBody().message());

        ResponseEntity<ApiResponse<Void>> constraint = handler.handleConstraintViolation(
                new ConstraintViolationException("id: must be >= 1", Set.of()));
        assertEquals(40001, constraint.getBody().code());
    }

    @Test
    void securityAndInfrastructureErrorsUseExpectedStatuses() {
        assertEquals(40300, handler.handleAccessDenied(new AccessDeniedException("no")).getBody().code());
        assertEquals(40100, handler.handleAuthentication(new BadCredentialsException("no")).getBody().code());
        assertEquals(40900, handler.handleOptimisticLock(new OptimisticLockingFailureException("x")).getBody().code());
        assertEquals(40900, handler.handleDataIntegrity(new DataIntegrityViolationException("x")).getBody().code());
        assertEquals(40400, handler.handleNoResource(mock(NoResourceFoundException.class)).getBody().code());
        assertEquals(40500, handler.handleMethodNotAllowed(
                new HttpRequestMethodNotSupportedException("PATCH")).getBody().code());
        assertEquals(41500, handler.handleUnsupportedMediaType(
                new HttpMediaTypeNotSupportedException("text/plain")).getBody().code());
        assertEquals(40600, handler.handleNotAcceptable(
                new HttpMediaTypeNotAcceptableException("application/xml")).getBody().code());
        assertEquals(50000, handler.handleUnexpected(new RuntimeException("boom")).getBody().code());
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, handler.handleUnexpected(new RuntimeException("boom")).getStatusCode());
    }

    @Test
    void noResourceMessageIsStable() {
        NoResourceFoundException ex = mock(NoResourceFoundException.class);
        ResponseEntity<ApiResponse<Void>> response = handler.handleNoResource(ex);
        assertEquals(40400, response.getBody().code());
    }

    static class Dummy {
        @SuppressWarnings("unused")
        void submit(Object body) {
        }
    }
}
