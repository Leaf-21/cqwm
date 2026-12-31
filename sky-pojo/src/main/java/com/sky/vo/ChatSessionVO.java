package com.sky.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 历史会话列表项
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatSessionVO implements Serializable {
    private static final long serialVersionUID = 1L;

    private String id;

    private String title;

    private Integer messageCount;

    private LocalDateTime lastMessageTime;

    private LocalDateTime createTime;
}
