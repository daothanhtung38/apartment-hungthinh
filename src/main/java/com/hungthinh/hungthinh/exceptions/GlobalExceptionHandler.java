package com.hungthinh.hungthinh.exceptions;


import com.hungthinh.hungthinh.models.global.ApiResult;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;


@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(org.springframework.web.HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResult<String>> handleUnsupportedMethod(org.springframework.web.HttpRequestMethodNotSupportedException ex) {
        var response = ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED);
        if (ex.getSupportedHttpMethods() != null) {
            response.allow(ex.getSupportedHttpMethods().toArray(org.springframework.http.HttpMethod[]::new));
        }
        return response.body(ApiResult.fail("Phương thức HTTP không được hỗ trợ cho API này"));
    }

    @ExceptionHandler({org.springframework.web.bind.MethodArgumentNotValidException.class,
            org.springframework.http.converter.HttpMessageNotReadableException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class,
            org.springframework.web.bind.MissingServletRequestParameterException.class})
    public ResponseEntity<ApiResult<String>> handleInvalidRequest(Exception ex) {
        return ResponseEntity.badRequest().body(ApiResult.fail("Dữ liệu yêu cầu không hợp lệ"));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResult<String>> handleAccessDeniedException(AccessDeniedException ex) {
        return ResponseEntity
                .status(HttpStatus.FORBIDDEN)
                .body(ApiResult.fail("Bạn không có quyền truy cập tài nguyên này"));
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ApiResult<String>> handleBadCredentialsException(BadCredentialsException ex) {
        return ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .body(ApiResult.fail("Tên đăng nhập hoặc mật khẩu không chính xác"));
    }

    @ExceptionHandler(SecurityException.class)
    public ResponseEntity<ApiResult<String>> handleSecurityException(SecurityException ex) {
        return ResponseEntity
                .status(HttpStatus.FORBIDDEN)
                .body(ApiResult.fail(ex.getMessage()));
    }

    @ExceptionHandler(UserMessageException.class)
    public ResponseEntity<ApiResult<String>> handleUserMessageException(UserMessageException ex) {
        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(ApiResult.fail(ex.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResult<Object>> handleAllException(Exception ex) {
        org.slf4j.LoggerFactory.getLogger(getClass()).error("Unhandled request failure requestId={}", org.slf4j.MDC.get("requestId"), ex);
        ApiResult<Object> result = new ApiResult<>();
        result.setUserMessage("Lỗi hệ thống, vui lòng thử lại sau.");
        return ResponseEntity.internalServerError().body(result);
    }
}

