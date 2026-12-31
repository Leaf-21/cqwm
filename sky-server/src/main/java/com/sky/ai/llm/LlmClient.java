package com.sky.ai.llm;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * OpenAI 兼容 Chat Completions 客户端（阿里云百炼 qwen3.8-flash）
 */
public interface LlmClient {

    /**
     * 是否配置了远程对话模型（AI_API_KEY 非空）
     */
    boolean isRemote();

    /**
     * 当前对话模型名
     */
    String modelName();

    /**
     * 非流式调用，可携带 tools 用于 Function Calling 规划轮
     */
    ChatCompletionResult chat(List<Map<String, Object>> messages, List<Map<String, Object>> tools);

    /**
     * 流式调用最终回答，逐 token 回调 onDelta，返回完整文本
     */
    String streamChat(List<Map<String, Object>> messages, Consumer<String> onDelta);
}
