package com.sky.exception;

/**
 * 检索/知识库业务异常
 */
public class RetrievalBusinessException extends BaseException {
    public RetrievalBusinessException() {
    }

    public RetrievalBusinessException(String msg) {
        super(msg);
    }
}
