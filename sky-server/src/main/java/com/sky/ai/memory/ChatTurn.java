package com.sky.ai.memory;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 对话上下文单轮消息（仅 user / assistant）
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChatTurn {
    private String role;
    private String content;
}
