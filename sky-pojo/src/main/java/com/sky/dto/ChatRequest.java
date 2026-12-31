package com.sky.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 对话流式请求
 */
@Data
public class ChatRequest implements Serializable {

    //为空时新建会话
    private String sessionId;

    //用户问题
    private String message;

    //是否启用知识库检索，默认 true；false 用于验收“关闭检索”
    private Boolean retrievalEnabled;
}
