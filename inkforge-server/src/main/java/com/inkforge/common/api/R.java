package com.inkforge.common.api;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 统一响应体（设计 4.1）：{@code { code, message, data }}。
 *
 * <p>约定：code=0 表示成功；非 0 为业务错误码（分段见 {@link ErrorCode}）。
 * SSE 端点不使用本结构。
 *
 * @param <T> data 载荷类型
 */
@Data
@AllArgsConstructor
public class R<T> {

    private int code;

    private String message;

    private T data;

    public static <T> R<T> ok() {
        return ok(null);
    }

    public static <T> R<T> ok(T data) {
        return new R<>(0, "ok", data);
    }

    public static <T> R<T> fail(ErrorCode errorCode) {
        return new R<>(errorCode.getCode(), errorCode.getMessage(), null);
    }

    public static <T> R<T> fail(int code, String message) {
        return new R<>(code, message, null);
    }
}