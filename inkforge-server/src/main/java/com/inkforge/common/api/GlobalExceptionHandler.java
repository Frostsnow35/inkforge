package com.inkforge.common.api;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常处理：所有异常统一转为 {@link R} 响应体（设计 4.1）。
 *
 * <p>约定：业务/校验类异常返回 HTTP 200 + 非 0 code（语义由 code 承载）；
 * 未预期的系统异常返回 HTTP 500，便于本地排查。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public R<Void> handleBusiness(BusinessException e) {
        log.warn("业务异常：code={}，message={}", e.getErrorCode().getCode(), e.getMessage());
        return R.fail(e.getErrorCode().getCode(), e.getMessage());
    }

    /** 乐观锁冲突（A-3）：HTTP 409 + 错误码 10003（任务 M1-3） */
    @ResponseStatus(HttpStatus.CONFLICT)
    @ExceptionHandler(com.inkforge.manuscript.version.SaveConflictException.class)
    public R<Void> handleSaveConflict(com.inkforge.manuscript.version.SaveConflictException e) {
        log.warn("内容保存冲突：{}", e.getMessage());
        return R.fail(ErrorCode.CONTENT_SAVE_CONFLICT.getCode(), e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public R<Void> handleValidation(MethodArgumentNotValidException e) {
        String detail = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + " " + f.getDefaultMessage())
                .reduce((a, b) -> a + "；" + b)
                .orElse("");
        return R.fail(ErrorCode.PARAM_INVALID.getCode(),
                ErrorCode.PARAM_INVALID.getMessage() + (detail.isEmpty() ? "" : "：" + detail));
    }

    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    @ExceptionHandler(Exception.class)
    public R<Void> handleUnknown(Exception e) {
        log.error("未捕获系统异常", e);
        return R.fail(ErrorCode.SYSTEM_ERROR);
    }
}