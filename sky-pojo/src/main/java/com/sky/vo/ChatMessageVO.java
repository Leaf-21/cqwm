package com.sky.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 历史消息视图
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatMessageVO implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;

    private String sessionId;

    private String role;

    private String content;

    private String toolName;

    private List<ChatSourceVO> sources = new ArrayList<>();

    private LocalDateTime createTime;
}
