package com.sky.exception;

/**
 * 组合套餐业务异常
 */
public class ComboBusinessException extends BaseException {
    public ComboBusinessException() {
    }

    public ComboBusinessException(String msg) {
        super(msg);
    }
}
