package com.sky.ai.chat;

import com.sky.ai.memory.ChatTurn;
import com.sky.entity.ChatSession;
import com.sky.vo.ChatMessageVO;
import com.sky.vo.ChatSessionVO;
import com.sky.vo.ChatSourceVO;

import java.util.List;

/**
 * 对话会话与消息持久化服务（MySQL 全量 + Redis 最近 N 轮）
 */
public interface ChatSessionService {

    /**
     * 获取或新建会话（校验归属）
     */
    ChatSession getOrCreate(Long userId, String sessionId);

    /**
     * 读取最近 N 轮上下文
     */
    List<ChatTurn> recentTurns(String sessionId);

    /**
     * 持久化用户消息并追加到上下文
     */
    void appendUserMessage(ChatSession session, String content);

    /**
     * 持久化助手消息与来源并追加到上下文
     */
    void appendAssistantMessage(String sessionId, String content, List<ChatSourceVO> sources);

    /**
     * 查询会话历史（校验归属）
     */
    List<ChatMessageVO> history(Long userId, String sessionId);

    /**
     * 查询当前用户最近的会话列表（最多 20 条）
     */
    List<ChatSessionVO> listSessions(Long userId);
}
