package com.hungthinh.hungthinh.controllers;

import java.util.function.Supplier;

import com.hungthinh.hungthinh.exceptions.UserMessageException;
import com.hungthinh.hungthinh.models.global.ApiResult;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;


public abstract class ApiBaseController {
    // Method mới cho việc xử lý ApiResult được tạo sẵn trong service
    protected <T> ResponseEntity<ApiResult<T>> executeApiResult(Supplier<ApiResult<T>> supplier) {
        try {
            ApiResult<T> result = supplier.get();
            return ResponseEntity.ok(result);
        } catch (UserMessageException ex) {
            return ResponseEntity.badRequest().body(ApiResult.fail(ex.getMessage()));
        } catch (AccessDeniedException ex) {
            throw ex;
        } catch (org.springframework.security.core.AuthenticationException ex) {
            throw ex;
        } catch (org.springframework.dao.DataIntegrityViolationException ex) {
            return ResponseEntity.status(409).body(ApiResult.fail("Dữ liệu bị trùng hoặc đang được tham chiếu; vui lòng kiểm tra lại"));
        } catch (Exception ex) {
            org.slf4j.LoggerFactory.getLogger(getClass()).error("API request failed requestId={}", org.slf4j.MDC.get("requestId"), ex);
            ApiResult<T> error = new ApiResult<>();
            error.setStatus(false);
            error.setUserMessage("Đã xảy ra lỗi.");
            return ResponseEntity.internalServerError().body(error);
        }
    }
}
