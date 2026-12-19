package com.inkforge.common.api;

import lombok.Getter;

/**
 * 业务异常：携带 {@link ErrorCode} 由 {@link GlobalExceptionHandler} 统一转为响应体。
 */
@Getter
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }

    /**
     * @param detail 追加到标准文案之后的细节信息（用于定位问题）
     */
    public BusinessException(ErrorCode errorCode, String detail) {
        super(errorCode.getMessage() + "：" + detail);
        this.errorCode = errorCode;
    }
}