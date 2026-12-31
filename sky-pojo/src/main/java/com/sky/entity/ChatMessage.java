package com.sky.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 对话消息（全量持久化）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatMessage implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;

    private String sessionId;

    //user / assistant / tool
    private String role;

    private String content;

    private String toolName;

    private String toolCallId;

    //来源列表 JSON
    private String sourcesJson;

    private LocalDateTime createTime;
}
