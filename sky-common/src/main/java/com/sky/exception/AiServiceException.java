package com.sky.exception;

/**
 * AI 服务调用异常
 */
public class AiServiceException extends BaseException {
    public AiServiceException() {
    }

    public AiServiceException(String msg) {
        super(msg);
    }

    public AiServiceException(String msg, Throwable cause) {
        super(msg);
        initCause(cause);
    }
}
