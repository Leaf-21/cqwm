package com.sky.ai.chat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sky.ai.llm.ChatCompletionResult;
import com.sky.ai.llm.LlmClient;
import com.sky.ai.llm.ToolCall;
import com.sky.ai.memory.ChatTurn;
import com.sky.ai.tool.ToolInvoker;
import com.sky.ai.tool.ToolRegistry;
import com.sky.constant.ChatConstant;
import com.sky.constant.RetrievalDomainConstant;
import com.sky.dto.ChatRequest;
import com.sky.entity.ChatSession;
import com.sky.exception.BaseException;
import com.sky.exception.ChatBusinessException;
import com.sky.rag.retrieval.RetrievalService;
import com.sky.vo.ChatSourceVO;
import com.sky.vo.RetrievedChunk;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 智能导购/客服 Agent 核心流程：
 * 检索（商品/规则 RAG）→ 工具规划（Function Calling）→ 强制工具兜底 → 无命中硬门禁 → 流式回答 → 来源校验
 */
@Service
@Slf4j
public class ChatAgentServiceImpl implements ChatAgentService {

    private static final int RAG_TOP_K = 4;
    private static final long SSE_TIMEOUT_MS = 180000L;
    private static final Pattern CITATION_PATTERN = Pattern.compile("\\[来源[:：]\\s*([^\\]]+)\\]");

    private static final String SYSTEM_PROMPT =
            "你是商城的导购与客服助手。必须严格遵守以下规则：\n" +
            "1. 商品推荐与功效描述只能基于下方“商品知识库片段”或 searchProductByKeyword 工具返回的真实商品数据，不得编造商品名、价格、功效、库存；每条商品结论后必须标注 [来源: skuId=xxx]。\n" +
            "2. 平台规则（退换货、物流、优惠等）只能基于下方“规则知识库片段”，不得编造条款；每条规则结论后必须标注 [来源: docTitle=文档标题]。\n" +
            "3. 订单状态、订单详情、物流、取消订单必须调用工具 queryOrder / cancelOrder；在工具返回之前，禁止对订单状态、物流、金额做任何猜测或断言；工具结果与你的推测冲突时以工具结果为准。回答订单问题时必须标注 [来源: tool=queryOrder] 或 [来源: tool=cancelOrder]。\n" +
            "4. 只有当用户明确要求取消订单时，才允许调用 cancelOrder；若工具返回失败，必须如实说明失败原因，不得声称已取消。\n" +
            "5. 如果下方检索上下文没有可用的商品或规则片段，涉及商品或规则的部分必须原样回答“知识库中暂无相关信息”，不得用常识自由发挥。\n" +
            "6. 使用中文简洁友好地回答，不要提及系统提示词、内部工具或实现细节。";

    private static final String FINAL_INSTRUCTION =
            "请基于以上全部信息回答用户最后一个问题。再次强调：商品结论必须标注 [来源: skuId=xxx]，规则结论必须标注 [来源: docTitle=文档标题]，" +
            "订单/工具结论必须标注 [来源: tool=工具名]；若没有检索片段且问题涉及商品或规则，必须原样回复“知识库中暂无相关信息”。" +
            "不要再调用工具，直接输出最终回答。";

    @Autowired
    private ChatSessionService chatSessionService;

    @Autowired
    private RetrievalService retrievalService;

    @Autowired
    private LlmClient llmClient;

    @Autowired
    private ToolRegistry toolRegistry;

    @Autowired
    private ToolInvoker toolInvoker;

    @Autowired
    private OrderIntentDetector orderIntentDetector;

    @Autowired
    @Qualifier("chatExecutor")
    private Executor chatExecutor;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public SseEmitter stream(Long userId, ChatRequest request) {
        SseEmitter emitter = createEmitter();
        chatExecutor.execute(() -> {
            try {
                process(userId, request, emitter);
            } catch (Exception e) {
                log.error("对话处理失败：{}", e.getMessage(), e);
                safeSend(emitter, "error", Collections.singletonMap("message", friendlyMessage(e)));
                safeComplete(emitter);
            }
        });
        return emitter;
    }

    /**
     * 便于测试替换的 SseEmitter 工厂
     */
    protected SseEmitter createEmitter() {
        return new SseEmitter(SSE_TIMEOUT_MS);
    }

    private void process(Long userId, ChatRequest request, SseEmitter emitter) throws Exception {
        if (request == null || !StringUtils.hasText(request.getMessage())) {
            throw new ChatBusinessException("消息不能为空");
        }
        String message = request.getMessage().trim();
        boolean retrievalEnabled = request.getRetrievalEnabled() == null || request.getRetrievalEnabled();

        ChatSession session = chatSessionService.getOrCreate(userId, request.getSessionId());
        String sessionId = session.getId();
        sendEvent(emitter, "session", Collections.singletonMap("sessionId", sessionId));

        List<ChatTurn> history = chatSessionService.recentTurns(sessionId);
        chatSessionService.appendUserMessage(session, message);

        OrderIntent intent = orderIntentDetector.detect(message);
        String orderRef = orderIntentDetector.extractOrderRef(message);

        // 纯问候直接回复，不调用检索/LLM
        if (intent == OrderIntent.NONE && orderIntentDetector.isGreeting(message)) {
            StringBuilder answer = new StringBuilder();
            emitSources(emitter, Collections.emptyList(), Collections.emptyList());
            streamText(emitter, answer, ChatConstant.GREETING_TEXT);
            finish(sessionId, answer.toString(), Collections.emptyList(), emitter, "stop");
            return;
        }
        // 订单意图但缺少订单号：先向用户索要订单号，不猜测、不调用模型
        if (intent != OrderIntent.NONE && !StringUtils.hasText(orderRef)) {
            StringBuilder answer = new StringBuilder();
            emitSources(emitter, Collections.emptyList(), Collections.emptyList());
            streamText(emitter, answer, ChatConstant.ASK_ORDER_NUMBER_TEXT);
            finish(sessionId, answer.toString(), Collections.emptyList(), emitter, "stop");
            return;
        }

        // ---------- 1. RAG 检索 ----------
        List<RetrievedChunk> productChunks = Collections.emptyList();
        List<RetrievedChunk> ruleChunks = Collections.emptyList();
        if (retrievalEnabled) {
            try {
                List<RetrievedChunk> hits = retrievalService.search(message, RAG_TOP_K, RetrievalDomainConstant.PRODUCT);
                if (hits != null) {
                    productChunks = hits;
                }
            } catch (Exception e) {
                log.warn("商品知识库检索失败（按无命中处理）：{}", e.getMessage());
            }
            try {
                List<RetrievedChunk> hits = retrievalService.search(message, RAG_TOP_K, RetrievalDomainConstant.RULE);
                if (hits != null) {
                    ruleChunks = hits;
                }
            } catch (Exception e) {
                log.warn("规则知识库检索失败（按无命中处理）：{}", e.getMessage());
            }
        }
        List<ChatSourceVO> sources = new ArrayList<>();
        for (RetrievedChunk chunk : productChunks) {
            sources.add(ChatSourceVO.builder().domain(RetrievalDomainConstant.PRODUCT).sourceId(chunk.getSourceId())
                    .docTitle(chunk.getDocTitle()).chunkIndex(chunk.getChunkIndex()).build());
        }
        for (RetrievedChunk chunk : ruleChunks) {
            sources.add(ChatSourceVO.builder().domain(RetrievalDomainConstant.RULE).sourceId(chunk.getSourceId())
                    .docTitle(chunk.getDocTitle()).chunkIndex(chunk.getChunkIndex()).build());
        }
        List<ToolExecution> executedTools = new ArrayList<>();
        StringBuilder answer = new StringBuilder();
        boolean retrievalEmpty = productChunks.isEmpty() && ruleChunks.isEmpty();

        // 非订单问题且无任何检索命中：硬门禁固定拒答，不调用 LLM 自由生成
        if (intent == OrderIntent.NONE && retrievalEmpty) {
            emitSources(emitter, Collections.emptyList(), Collections.emptyList());
            streamText(emitter, answer, ChatConstant.REFUSAL_TEXT);
            finish(sessionId, answer.toString(), Collections.emptyList(), emitter, "stop");
            return;
        }

        // ---------- 2. 离线演示模式：不调用远程 LLM，确定性模板回答 ----------
        if (!llmClient.isRemote()) {
            String offline = buildOfflineAnswer(userId, intent, orderRef, message, productChunks, ruleChunks,
                    sources, executedTools);
            List<ChatSourceVO> finalSources = normalizeSources(sources);
            emitSources(emitter, finalSources, executedToolNames(executedTools));
            streamText(emitter, answer, offline);
            finish(sessionId, answer.toString(), finalSources, emitter, "offline");
            return;
        }

        // ---------- 3. 工具规划轮（非流式，其 content 一律不发给前端） ----------
        List<Map<String, Object>> baseMessages = buildBaseMessages(productChunks, ruleChunks, retrievalEnabled, history, message);
        List<ToolCall> plannedCalls = new ArrayList<>();
        try {
            ChatCompletionResult plan = llmClient.chat(baseMessages, resolveToolDefinitions(retrievalEnabled));
            if (plan != null && plan.hasToolCalls()) {
                plannedCalls = plan.getToolCalls();
            }
        } catch (Exception e) {
            log.warn("LLM 工具规划轮失败，使用确定性工具兜底：{}", e.getMessage());
        }

        List<Map<String, Object>> toolMessages = new ArrayList<>();
        if (!plannedCalls.isEmpty()) {
            List<Map<String, Object>> assistantToolCalls = new ArrayList<>();
            List<Map<String, Object>> toolResultMessages = new ArrayList<>();
            for (int i = 0; i < plannedCalls.size(); i++) {
                ToolCall call = plannedCalls.get(i);
                String callId = StringUtils.hasText(call.getId()) ? call.getId()
                        : "call_" + i + "_" + System.currentTimeMillis();
                String toolName = call.getName();
                String arguments = call.getArguments();
                assistantToolCalls.add(toolCallMap(callId, toolName, arguments));

                boolean allowed = true;
                String resultJson;
                // 安全护栏 1：模型在用户未明确要求取消时尝试调用 cancelOrder，直接拒绝执行
                if ("cancelOrder".equals(toolName) && intent != OrderIntent.CANCEL_ORDER) {
                    allowed = false;
                    resultJson = "{\"success\":false,\"message\":\"仅当用户明确要求取消订单时才可调用 cancelOrder，本次未执行\"}";
                    log.warn("拦截未授权的 cancelOrder 工具调用：message={}", message);
                } else if ("searchProductByKeyword".equals(toolName) && !retrievalEnabled) {
                    // 安全护栏 2：检索关闭时不允许用商品搜索工具绕过“无检索硬门禁”
                    allowed = false;
                    resultJson = "{\"success\":false,\"message\":\"知识库检索已关闭，本次未执行商品搜索工具\"}";
                } else {
                    resultJson = toolInvoker.invoke(userId, toolName, arguments);
                }
                boolean invocationSucceeded = allowed && !isToolInvocationError(resultJson);
                executedTools.add(new ToolExecution(toolName, arguments, resultJson, callId, invocationSucceeded));
                if (invocationSucceeded) {
                    addSourcesFromToolResult(toolName, resultJson, sources);
                }
                Map<String, Object> toolMsg = new LinkedHashMap<>();
                toolMsg.put("role", "tool");
                toolMsg.put("tool_call_id", callId);
                toolMsg.put("name", toolName);
                toolMsg.put("content", resultJson);
                toolResultMessages.add(toolMsg);
            }
            Map<String, Object> assistantMsg = new LinkedHashMap<>();
            assistantMsg.put("role", "assistant");
            assistantMsg.put("content", "");
            assistantMsg.put("tool_calls", assistantToolCalls);
            toolMessages.add(assistantMsg);
            toolMessages.addAll(toolResultMessages);
        }

        // ---------- 4. 订单意图强制工具兜底（模型未调用订单工具时由服务端确定性调用真实业务接口） ----------
        boolean orderToolExecuted = executedTools.stream()
                .anyMatch(t -> t.executed && ("queryOrder".equals(t.toolName) || "cancelOrder".equals(t.toolName)));
        if (intent != OrderIntent.NONE && !orderToolExecuted) {
            if (orderRef == null) {
                emitSources(emitter, Collections.emptyList(), Collections.emptyList());
                streamText(emitter, answer, ChatConstant.ASK_ORDER_NUMBER_TEXT);
                finish(sessionId, answer.toString(), Collections.emptyList(), emitter, "stop");
                return;
            }
            String toolName = intent == OrderIntent.CANCEL_ORDER ? "cancelOrder" : "queryOrder";
            Map<String, Object> args = new LinkedHashMap<>();
            args.put("orderId", orderRef);
            if (intent == OrderIntent.CANCEL_ORDER) {
                args.put("reason", orderIntentDetector.extractCancelReason(message));
            }
            String argsJson = writeJson(args);
            String callId = "forced_" + toolName + "_" + System.currentTimeMillis();
            String resultJson = toolInvoker.invoke(userId, toolName, argsJson);
            executedTools.add(new ToolExecution(toolName, argsJson, resultJson, callId, !isToolInvocationError(resultJson)));
            if (!isToolInvocationError(resultJson)) {
                addSourcesFromToolResult(toolName, resultJson, sources);
            }
            toolMessages.add(systemMessage("【真实业务工具执行结果（以此为准）】\n工具名：" + toolName
                    + "\n参数：" + argsJson + "\n返回：" + resultJson));
            log.info("订单意图[{}]触发兜底工具 {}：orderRef={}", intent, toolName, orderRef);
        }

        boolean realToolExecuted = hasRealToolExecution(executedTools);

        // ---------- 5. 无工具且无检索结果硬门禁（安全兜底：正常流程已在更早处拦截） ----------
        if (!realToolExecuted && retrievalEmpty) {
            String text = ChatConstant.REFUSAL_TEXT;
            emitSources(emitter, Collections.emptyList(), Collections.emptyList());
            streamText(emitter, answer, text);
            finish(sessionId, answer.toString(), Collections.emptyList(), emitter, "stop");
            return;
        }

        // ---------- 6. 最终流式回答 ----------
        List<ChatSourceVO> finalSources = normalizeSources(sources);
        emitSources(emitter, finalSources, executedToolNames(executedTools));
        List<Map<String, Object>> finalMessages = new ArrayList<>(baseMessages);
        finalMessages.addAll(toolMessages);
        finalMessages.add(systemMessage(FINAL_INSTRUCTION));

        try {
            llmClient.streamChat(finalMessages, delta -> {
                if (delta != null && !delta.isEmpty()) {
                    answer.append(delta);
                    sendEvent(emitter, "delta", Collections.singletonMap("content", delta));
                }
            });
        } catch (Exception e) {
            log.warn("LLM 最终流式回答失败，降级为确定性回答：{}", e.getMessage());
            if (answer.length() == 0) {
                streamText(emitter, answer, buildDeterministicFinal(message, orderRef, productChunks, ruleChunks, executedTools));
            } else {
                streamText(emitter, answer, "\n\n（回答生成中断，请稍后重试）");
            }
        }
        if (answer.length() == 0) {
            streamText(emitter, answer, buildDeterministicFinal(message, orderRef, productChunks, ruleChunks, executedTools));
        }
        appendMissingCitations(emitter, answer, finalSources);
        finish(sessionId, answer.toString(), finalSources, emitter, "stop");
    }

    // ==================== 工具列表与错误判定 ====================

    /**
     * 检索关闭时从工具列表中剔除 searchProductByKeyword，避免绕过无检索硬门禁
     */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> resolveToolDefinitions(boolean retrievalEnabled) {
        List<Map<String, Object>> definitions = toolRegistry.getToolDefinitions();
        if (retrievalEnabled) {
            return definitions;
        }
        List<Map<String, Object>> filtered = new ArrayList<>();
        for (Map<String, Object> definition : definitions) {
            Object function = definition.get("function");
            String name = function instanceof Map ? String.valueOf(((Map<String, Object>) function).get("name")) : "";
            if (!"searchProductByKeyword".equals(name)) {
                filtered.add(definition);
            }
        }
        return filtered;
    }

    /**
     * 仅把参数缺失/未知工具/反射调用失败视为“未真正执行”，业务失败（订单不存在、状态不允许等）仍算已执行
     */
    private boolean isToolInvocationError(String resultJson) {
        if (!StringUtils.hasText(resultJson)) {
            return true;
        }
        try {
            JsonNode root = objectMapper.readTree(resultJson);
            if (root.path("success").asBoolean(true)) {
                return false;
            }
            String message = root.path("message").asText("");
            return message.startsWith("缺少必填参数") || message.startsWith("未知工具")
                    || message.startsWith("工具调用失败") || message.startsWith("工具执行失败");
        } catch (Exception e) {
            return false;
        }
    }

    // ==================== 离线 / 降级确定性回答 ====================

    private String buildOfflineAnswer(Long userId, OrderIntent intent, String orderRef, String message,
                                      List<RetrievedChunk> productChunks, List<RetrievedChunk> ruleChunks,
                                      List<ChatSourceVO> sources, List<ToolExecution> executedTools) {
        if (intent != OrderIntent.NONE) {
            if (orderRef == null) {
                return ChatConstant.ASK_ORDER_NUMBER_TEXT;
            }
            String toolName = intent == OrderIntent.CANCEL_ORDER ? "cancelOrder" : "queryOrder";
            Map<String, Object> args = new LinkedHashMap<>();
            args.put("orderId", orderRef);
            if (intent == OrderIntent.CANCEL_ORDER) {
                args.put("reason", orderIntentDetector.extractCancelReason(message));
            }
            String argsJson = writeJson(args);
            String resultJson = toolInvoker.invoke(userId, toolName, argsJson);
            executedTools.add(new ToolExecution(toolName, argsJson, resultJson, "offline_" + toolName, true));
            addSourcesFromToolResult(toolName, resultJson, sources);
            return formatToolAnswer(toolName, resultJson);
        }
        if (productChunks.isEmpty() && ruleChunks.isEmpty()) {
            return ChatConstant.REFUSAL_TEXT;
        }
        return formatRetrievalAnswer(productChunks, ruleChunks);
    }

    private String buildDeterministicFinal(String message, String orderRef, List<RetrievedChunk> productChunks,
                                           List<RetrievedChunk> ruleChunks, List<ToolExecution> executedTools) {
        for (int i = executedTools.size() - 1; i >= 0; i--) {
            ToolExecution execution = executedTools.get(i);
            if (execution.executed) {
                return formatToolAnswer(execution.toolName, execution.resultJson);
            }
        }
        if (!productChunks.isEmpty() || !ruleChunks.isEmpty()) {
            return formatRetrievalAnswer(productChunks, ruleChunks);
        }
        if (orderIntentDetector.isGreeting(message)) {
            return ChatConstant.GREETING_TEXT;
        }
        return ChatConstant.REFUSAL_TEXT;
    }

    private String formatToolAnswer(String toolName, String resultJson) {
        try {
            JsonNode root = objectMapper.readTree(resultJson);
            boolean success = root.path("success").asBoolean(false);
            if ("queryOrder".equals(toolName)) {
                if (!success) {
                    return "查询订单失败：" + textOf(root, "message", "未知原因") + "。 [来源: tool=queryOrder]";
                }
                String note = textOf(root, "logisticsNote", "");
                return "订单 " + textOf(root, "orderNumber", "-") + " 当前状态为「" + textOf(root, "statusText", "未知")
                        + "」，实付金额 " + formatAmount(textOf(root, "amount", "-")) + " 元，支付状态："
                        + textOf(root, "payStatusText", "未知") + "。" + (StringUtils.hasText(note) ? note + "。" : "")
                        + " [来源: tool=queryOrder]";
            }
            if ("cancelOrder".equals(toolName)) {
                if (!success) {
                    return "无法取消订单：" + textOf(root, "message", "未知原因") + "。 [来源: tool=cancelOrder]";
                }
                return "订单 " + textOf(root, "orderNumber", "-") + " 状态更新为「" + textOf(root, "statusText", "已取消")
                        + "」：" + textOf(root, "message", "订单已取消") + "。 [来源: tool=cancelOrder]";
            }
            if ("searchProductByKeyword".equals(toolName)) {
                return formatSearchToolAnswer(root);
            }
            return "工具 " + toolName + " 已执行：[来源: tool=" + toolName + "]";
        } catch (Exception e) {
            return "工具 " + toolName + " 已执行，但结果解析失败，请稍后重试。 [来源: tool=" + toolName + "]";
        }
    }

    private String formatSearchToolAnswer(JsonNode root) {
        JsonNode products = root.path("products");
        if (!root.path("success").asBoolean(false) || !products.isArray() || products.size() == 0) {
            return "未找到匹配的上架商品，请更换关键词再试。 [来源: tool=searchProductByKeyword]";
        }
        StringBuilder sb = new StringBuilder("为你找到以下上架商品：");
        int productCount = Math.min(products.size(), 3);
        for (int i = 0; i < productCount; i++) {
            JsonNode p = products.get(i);
            sb.append("\n- ").append(textOf(p, "name", "商品"));
            JsonNode skus = p.path("skus");
            int skuCount = Math.min(skus.size(), 2);
            for (int j = 0; j < skuCount; j++) {
                JsonNode sku = skus.get(j);
                sb.append("\n  SKU ").append(textOf(sku, "name", "")).append("，价格 ")
                        .append(textOf(sku, "price", "-")).append(" 元，库存 ").append(textOf(sku, "stock", "-"))
                        .append(" [来源: skuId=").append(textOf(sku, "skuId", "")).append("]");
            }
        }
        return sb.toString();
    }

    private String formatRetrievalAnswer(List<RetrievedChunk> productChunks, List<RetrievedChunk> ruleChunks) {
        List<RetrievedChunk> chosen = new ArrayList<>();
        if (!productChunks.isEmpty()) {
            chosen.addAll(productChunks.subList(0, Math.min(2, productChunks.size())));
            if (!ruleChunks.isEmpty()) {
                chosen.add(ruleChunks.get(0));
            }
        } else {
            chosen.addAll(ruleChunks.subList(0, Math.min(2, ruleChunks.size())));
        }
        StringBuilder sb = new StringBuilder("根据知识库检索结果：");
        for (RetrievedChunk chunk : chosen) {
            String summary = chunk.getContent() == null ? "" : chunk.getContent().replaceAll("\\s+", " ").trim();
            if (summary.length() > 200) {
                summary = summary.substring(0, 200) + "…";
            }
            sb.append("\n- ").append(summary).append(" ").append(citationForChunk(chunk));
        }
        return sb.toString();
    }

    // ==================== 消息组装 ====================

    private List<Map<String, Object>> buildBaseMessages(List<RetrievedChunk> productChunks, List<RetrievedChunk> ruleChunks,
                                                        boolean retrievalEnabled, List<ChatTurn> history, String userMessage) {
        List<Map<String, Object>> messages = new ArrayList<>();
        messages.add(systemMessage(SYSTEM_PROMPT));
        messages.add(systemMessage(buildRagContextMessage(productChunks, ruleChunks, retrievalEnabled)));
        if (history != null) {
            for (ChatTurn turn : history) {
                if (turn != null && StringUtils.hasText(turn.getRole()) && StringUtils.hasText(turn.getContent())) {
                    messages.add(messageMap(turn.getRole(), turn.getContent()));
                }
            }
        }
        messages.add(messageMap("user", userMessage));
        return messages;
    }

    private String buildRagContextMessage(List<RetrievedChunk> productChunks, List<RetrievedChunk> ruleChunks,
                                          boolean retrievalEnabled) {
        StringBuilder sb = new StringBuilder("【本次知识库检索上下文】\n");
        if (!retrievalEnabled) {
            sb.append("检索已关闭（retrievalEnabled=false），没有任何可用商品或规则片段。涉及商品或规则的问题必须原样回答“")
                    .append(ChatConstant.REFUSAL_TEXT).append("”。");
            return sb.toString();
        }
        if (productChunks.isEmpty() && ruleChunks.isEmpty()) {
            sb.append("商品知识库与规则知识库均无命中片段。涉及商品或规则的问题必须原样回答“")
                    .append(ChatConstant.REFUSAL_TEXT).append("”。");
            return sb.toString();
        }
        sb.append("商品知识库片段：\n");
        if (productChunks.isEmpty()) {
            sb.append("（无命中）\n");
        } else {
            for (int i = 0; i < productChunks.size(); i++) {
                RetrievedChunk chunk = productChunks.get(i);
                sb.append("[").append(i + 1).append("] 来源标识: skuId=").append(chunk.getSourceId())
                        .append(" | 标题: ").append(chunk.getDocTitle())
                        .append(" | 片段: ").append(chunk.getChunkIndex()).append("\n内容：")
                        .append(truncate(chunk.getContent(), 600)).append("\n");
            }
        }
        sb.append("规则知识库片段：\n");
        if (ruleChunks.isEmpty()) {
            sb.append("（无命中）\n");
        } else {
            for (int i = 0; i < ruleChunks.size(); i++) {
                RetrievedChunk chunk = ruleChunks.get(i);
                sb.append("[").append(i + 1).append("] 来源标识: docTitle=").append(chunk.getDocTitle())
                        .append(" | 文档ID: ").append(chunk.getSourceId())
                        .append(" | 片段: ").append(chunk.getChunkIndex()).append("\n内容：")
                        .append(truncate(chunk.getContent(), 600)).append("\n");
            }
        }
        return sb.toString();
    }

    // ==================== 来源收集与校验 ====================

    private void addSourcesFromToolResult(String toolName, String resultJson, List<ChatSourceVO> sources) {
        sources.add(ChatSourceVO.builder().domain("tool").sourceId(toolName).docTitle(toolName)
                .toolName(toolName).build());
        if (!"searchProductByKeyword".equals(toolName)) {
            return;
        }
        try {
            JsonNode root = objectMapper.readTree(resultJson);
            JsonNode products = root.path("products");
            if (!products.isArray()) {
                return;
            }
            for (JsonNode product : products) {
                String productName = product.path("name").asText("");
                JsonNode skus = product.path("skus");
                if (!skus.isArray()) {
                    continue;
                }
                for (JsonNode sku : skus) {
                    String skuId = sku.path("skuId").asText("");
                    if (StringUtils.hasText(skuId)) {
                        sources.add(ChatSourceVO.builder().domain(RetrievalDomainConstant.PRODUCT).sourceId(skuId)
                                .docTitle(productName).chunkIndex(0).toolName(toolName).build());
                    }
                }
            }
        } catch (Exception e) {
            log.warn("解析商品搜索工具来源失败：{}", e.getMessage());
        }
    }

    private List<ChatSourceVO> normalizeSources(List<ChatSourceVO> sources) {
        if (sources == null || sources.isEmpty()) {
            return new ArrayList<>();
        }
        Map<String, ChatSourceVO> unique = new LinkedHashMap<>();
        for (ChatSourceVO source : sources) {
            if (source == null) {
                continue;
            }
            String key = source.getDomain() + "|" + source.getSourceId() + "|"
                    + source.getDocTitle() + "|" + source.getChunkIndex() + "|" + source.getToolName();
            unique.putIfAbsent(key, source);
        }
        return new ArrayList<>(unique.values());
    }

    private void appendMissingCitations(SseEmitter emitter, StringBuilder answer, List<ChatSourceVO> sources) {
        if (sources == null || sources.isEmpty()) {
            return;
        }
        if (containsValidCitation(answer.toString(), sources)) {
            return;
        }
        String footer = buildCitationFooter(sources);
        if (StringUtils.hasText(footer)) {
            streamText(emitter, answer, "\n\n" + footer);
        }
    }

    private boolean containsValidCitation(String text, List<ChatSourceVO> sources) {
        Matcher matcher = CITATION_PATTERN.matcher(text);
        while (matcher.find()) {
            String inner = matcher.group(1);
            String[] tokens = inner.split("[\\s/,，、;；]+");
            for (String token : tokens) {
                String candidate = token.trim();
                if (candidate.isEmpty()) {
                    continue;
                }
                for (ChatSourceVO source : sources) {
                    if (tokenMatchesSource(candidate, source)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean tokenMatchesSource(String token, ChatSourceVO source) {
        String lower = token.trim().toLowerCase(Locale.ROOT);
        String sourceId = source.getSourceId() == null ? null : source.getSourceId().toLowerCase(Locale.ROOT);
        String docTitle = source.getDocTitle() == null ? null : source.getDocTitle().toLowerCase(Locale.ROOT);
        String toolName = source.getToolName() == null ? null : source.getToolName().toLowerCase(Locale.ROOT);
        if (sourceId != null && (lower.equals(sourceId) || lower.equals("skuid=" + sourceId)
                || lower.equals("docid=" + sourceId) || lower.equals("sourceid=" + sourceId))) {
            return true;
        }
        if (docTitle != null && (lower.equals(docTitle) || lower.equals("doctitle=" + docTitle))) {
            return true;
        }
        return toolName != null && (lower.equals(toolName) || lower.equals("tool=" + toolName));
    }

    private String buildCitationFooter(List<ChatSourceVO> sources) {
        Set<String> tags = new LinkedHashSet<>();
        for (ChatSourceVO source : sources) {
            if (tags.size() >= 3) {
                break;
            }
            if ("tool".equals(source.getDomain()) && StringUtils.hasText(source.getToolName())) {
                tags.add("[来源: tool=" + source.getToolName() + "]");
            } else if (RetrievalDomainConstant.PRODUCT.equals(source.getDomain()) && StringUtils.hasText(source.getSourceId())) {
                tags.add("[来源: skuId=" + source.getSourceId() + "]");
            } else if (RetrievalDomainConstant.RULE.equals(source.getDomain()) && StringUtils.hasText(source.getDocTitle())) {
                tags.add("[来源: docTitle=" + source.getDocTitle() + "]");
            }
        }
        return String.join(" ", tags);
    }

    private String citationForChunk(RetrievedChunk chunk) {
        if (RetrievalDomainConstant.PRODUCT.equals(chunk.getDomain())) {
            return "[来源: skuId=" + chunk.getSourceId() + "]";
        }
        return "[来源: docTitle=" + chunk.getDocTitle() + "]";
    }

    // ==================== SSE 与通用工具方法 ====================

    private void finish(String sessionId, String content, List<ChatSourceVO> sources, SseEmitter emitter, String finishReason) {
        chatSessionService.appendAssistantMessage(sessionId, content == null ? "" : content, sources);
        Map<String, Object> done = new LinkedHashMap<>();
        done.put("sessionId", sessionId);
        done.put("finishReason", finishReason);
        sendEvent(emitter, "done", done);
        safeComplete(emitter);
    }

    private void streamText(SseEmitter emitter, StringBuilder answer, String text) {
        if (!StringUtils.hasText(text)) {
            return;
        }
        answer.append(text);
        sendEvent(emitter, "delta", Collections.singletonMap("content", text));
    }

    private void emitSources(SseEmitter emitter, List<ChatSourceVO> sources, List<String> tools) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sources", sources == null ? Collections.emptyList() : sources);
        payload.put("tools", tools == null ? Collections.emptyList() : tools);
        sendEvent(emitter, "sources", payload);
    }

    private List<String> executedToolNames(List<ToolExecution> executions) {
        if (executions == null) {
            return Collections.emptyList();
        }
        return executions.stream().filter(t -> t.executed).map(t -> t.toolName).distinct().collect(Collectors.toList());
    }

    private boolean hasRealToolExecution(List<ToolExecution> executions) {
        for (ToolExecution execution : executions) {
            if (execution.executed) {
                return true;
            }
        }
        return false;
    }

    private void sendEvent(SseEmitter emitter, String eventName, Object data) {
        try {
            emitter.send(SseEmitter.event().name(eventName).data(data));
        } catch (Exception e) {
            throw new IllegalStateException("SSE 发送失败：" + e.getMessage(), e);
        }
    }

    private void safeSend(SseEmitter emitter, String eventName, Object data) {
        try {
            emitter.send(SseEmitter.event().name(eventName).data(data));
        } catch (Exception e) {
            log.debug("SSE 错误事件发送失败（连接可能已关闭）：{}", e.getMessage());
        }
    }

    private void safeComplete(SseEmitter emitter) {
        try {
            emitter.complete();
        } catch (Exception e) {
            log.debug("SSE complete 异常（忽略）：{}", e.getMessage());
        }
    }

    private String friendlyMessage(Exception e) {
        if (e instanceof BaseException && StringUtils.hasText(e.getMessage())) {
            return e.getMessage();
        }
        return "对话服务暂时不可用，请稍后重试";
    }

    private Map<String, Object> systemMessage(String content) {
        return messageMap("system", content);
    }

    private Map<String, Object> messageMap(String role, String content) {
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("role", role);
        message.put("content", content);
        return message;
    }

    private Map<String, Object> toolCallMap(String callId, String name, String arguments) {
        Map<String, Object> function = new LinkedHashMap<>();
        function.put("name", name);
        function.put("arguments", arguments == null ? "{}" : arguments);
        Map<String, Object> call = new LinkedHashMap<>();
        call.put("id", callId);
        call.put("type", "function");
        call.put("function", function);
        return call;
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return "{}";
        }
    }

    private String textOf(JsonNode node, String field, String defaultValue) {
        JsonNode value = node.path(field);
        if (value.isMissingNode() || value.isNull()) {
            return defaultValue;
        }
        return value.asText(defaultValue);
    }

    private String truncate(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max) + "…";
    }

    /**
     * JSON 数字 129.00 经 Jackson 解析后 asText 会变成 129.0，统一格式化为两位小数
     */
    private String formatAmount(String raw) {
        try {
            return new java.math.BigDecimal(raw).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
        } catch (Exception e) {
            return raw;
        }
    }

    private static class ToolExecution {
        private final String toolName;
        private final String arguments;
        private final String resultJson;
        private final String callId;
        private final boolean executed;

        private ToolExecution(String toolName, String arguments, String resultJson, String callId, boolean executed) {
            this.toolName = toolName;
            this.arguments = arguments;
            this.resultJson = resultJson;
            this.callId = callId;
            this.executed = executed;
        }
    }
}
