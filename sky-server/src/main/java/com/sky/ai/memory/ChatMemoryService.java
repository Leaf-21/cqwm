package com.sky.ai.memory;

import java.util.List;

/**
 * 最近 N 轮对话上下文缓存（Redis key: chat:session:{sessionId}）
 */
public interface ChatMemoryService {

    /**
     * 追加一轮消息，并裁剪为最近 sky 配置的轮数（默认 10 轮 = 20 条）
     */
    void appendTurn(String sessionId, String role, String content);

    /**
     * 按时间顺序返回最近的消息
     */
    List<ChatTurn> getRecent(String sessionId);

    /**
     * 清理某会话上下文缓存
     */
    void clear(String sessionId);
}
