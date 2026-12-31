package com.sky.ai.chat;

import com.sky.dto.ChatRequest;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 智能导购/客服 Agent：RAG + Function Calling + SSE 流式
 */
public interface ChatAgentService {

    /**
     * 发起流式对话，返回 SseEmitter；事件：session / sources / delta / done / error
     */
    SseEmitter stream(Long userId, ChatRequest request);
}
