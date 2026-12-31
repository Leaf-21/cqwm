package com.sky.exception;

/**
 * 会话不存在或不属于当前用户
 */
public class ChatSessionNotFoundException extends BaseException {
    public ChatSessionNotFoundException() {
    }

    public ChatSessionNotFoundException(String msg) {
        super(msg);
    }
}
