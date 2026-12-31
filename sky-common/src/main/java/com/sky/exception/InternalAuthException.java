package com.sky.exception;

/**
 * 内部接口鉴权失败异常
 */
public class InternalAuthException extends BaseException {
    public InternalAuthException() {
    }

    public InternalAuthException(String msg) {
        super(msg);
    }
}
