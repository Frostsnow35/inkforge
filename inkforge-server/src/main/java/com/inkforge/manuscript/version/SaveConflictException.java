package com.inkforge.manuscript.version;

/**
 * 内容保存冲突（A-3 乐观锁：baseUpdatedAt 过期）。
 * 由 GlobalExceptionHandler 映射为 HTTP 409 + 错误码 10003。
 */
public class SaveConflictException extends RuntimeException {

    public SaveConflictException(String message) {
        super(message);
    }
}