package com.sky.exception;

/**
 * 对话/Agent 业务异常
 */
public class ChatBusinessException extends BaseException {
    public ChatBusinessException() {
    }

    public ChatBusinessException(String msg) {
        super(msg);
    }
}
