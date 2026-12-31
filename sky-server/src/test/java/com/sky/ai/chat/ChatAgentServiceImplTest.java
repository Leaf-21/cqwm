package com.sky.ai.chat;

import com.sky.ai.llm.ChatCompletionResult;
import com.sky.ai.llm.LlmClient;
import com.sky.ai.llm.ToolCall;
import com.sky.ai.tool.ToolInvoker;
import com.sky.ai.tool.ToolRegistry;
import com.sky.constant.ChatConstant;
import com.sky.dto.ChatRequest;
import com.sky.entity.ChatSession;
import com.sky.exception.AiServiceException;
import com.sky.rag.retrieval.RetrievalService;
import com.sky.vo.ChatSourceVO;
import com.sky.vo.RetrievedChunk;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatAgentServiceImplTest {

    private static final String QUERY_RESULT = "{\"success\":true,\"orderNumber\":\"20250101001\",\"status\":2,"
            + "\"statusText\":\"待发货\",\"amount\":129.00,\"payStatusText\":\"已支付\","
            + "\"logisticsNote\":\"订单已支付，等待商家发货，暂无物流单号\"}";

    @Mock
    private ChatSessionService chatSessionService;
    @Mock
    private RetrievalService retrievalService;
    @Mock
    private LlmClient llmClient;
    @Mock
    private ToolRegistry toolRegistry;
    @Mock
    private ToolInvoker toolInvoker;

    private TestAgentService service;

    /**
     * 使用自定义 SseEmitter 捕获事件，保证异步 process 在测试线程同步执行
     */
    private static class TestAgentService extends ChatAgentServiceImpl {
        private CapturingSseEmitter emitter;

        @Override
        protected SseEmitter createEmitter() {
            this.emitter = new CapturingSseEmitter();
            return emitter;
        }
    }

    @BeforeEach
    void setUp() {
        service = new TestAgentService();
        ReflectionTestUtils.setField(service, "chatSessionService", chatSessionService);
        ReflectionTestUtils.setField(service, "retrievalService", retrievalService);
        ReflectionTestUtils.setField(service, "llmClient", llmClient);
        ReflectionTestUtils.setField(service, "toolRegistry", toolRegistry);
        ReflectionTestUtils.setField(service, "toolInvoker", toolInvoker);
        ReflectionTestUtils.setField(service, "orderIntentDetector", new OrderIntentDetector());
        ReflectionTestUtils.setField(service, "chatExecutor", (Executor) Runnable::run);
    }

    private void stubSession() {
        when(chatSessionService.getOrCreate(1L, null)).thenReturn(
                ChatSession.builder().id("s1").userId(1L).title("新对话").build());
        when(chatSessionService.recentTurns("s1")).thenReturn(Collections.emptyList());
    }

    private ChatRequest request(String message, Boolean retrievalEnabled) {
        ChatRequest request = new ChatRequest();
        request.setMessage(message);
        request.setRetrievalEnabled(retrievalEnabled);
        return request;
    }

    private RetrievedChunk productChunk() {
        return RetrievedChunk.builder().content("商品名称：敏感肌修护保湿面霜 50ml 卖点：敏感肌可用 神经酰胺修护")
                .sourceId("1001").score(0.98).domain("product").docTitle("敏感肌修护保湿面霜").chunkIndex(0).build();
    }

    private List<Map<String, Object>> dummyTools() {
        List<Map<String, Object>> tools = new ArrayList<>();
        tools.add(Collections.singletonMap("type", "function"));
        return tools;
    }

    private void stubStreamingAnswer(String... deltas) {
        when(llmClient.streamChat(anyList(), any())).thenAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            Consumer<String> consumer = invocation.getArgument(1);
            StringBuilder full = new StringBuilder();
            for (String delta : deltas) {
                consumer.accept(delta);
                full.append(delta);
            }
            return full.toString();
        });
    }

    @Test
    void remoteProductQuestion_streamsAnswerAndAppendsVerifiedCitation() {
        stubSession();
        String message = "这款面霜敏感肌能用吗";
        when(llmClient.isRemote()).thenReturn(true);
        when(retrievalService.search(message, 4, "product")).thenReturn(Collections.singletonList(productChunk()));
        when(retrievalService.search(message, 4, "rule")).thenReturn(Collections.emptyList());
        when(toolRegistry.getToolDefinitions()).thenReturn(dummyTools());
        when(llmClient.chat(anyList(), anyList())).thenReturn(ChatCompletionResult.builder()
                .content("planner-content-must-be-ignored").finishReason("stop").build());
        stubStreamingAnswer("这款面霜适合敏感肌", "，含神经酰胺。");

        service.stream(1L, request(message, true));

        CapturingSseEmitter emitter = service.emitter;
        assertThat(emitter.eventNames()).containsExactly("session", "sources", "delta", "delta", "delta", "done");
        assertThat(emitter.deltaText()).isEqualTo("这款面霜适合敏感肌，含神经酰胺。\n\n[来源: skuId=1001]");
        assertThat(emitter.deltaText()).doesNotContain("planner-content-must-be-ignored");
        assertThat(emitter.isCompleted()).isTrue();

        Map<String, Object> sourcesPayload = emitter.firstPayload("sources");
        assertThat((List<?>) sourcesPayload.get("tools")).isEmpty();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ChatSourceVO>> sourcesCaptor = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<String> contentCaptor = ArgumentCaptor.forClass(String.class);
        verify(chatSessionService).appendAssistantMessage(eq("s1"), contentCaptor.capture(), sourcesCaptor.capture());
        assertThat(contentCaptor.getValue()).contains("[来源: skuId=1001]");
        assertThat(sourcesCaptor.getValue()).extracting(ChatSourceVO::getSourceId).contains("1001");
        verifyNoInteractions(toolInvoker);
    }

    @Test
    @SuppressWarnings("unchecked")
    void remoteOrderQuery_runsToolBeforeFinalStreamAndNeverStreamsPlannerContent() {
        stubSession();
        String message = "帮我查一下订单 20250101001 的状态";
        when(llmClient.isRemote()).thenReturn(true);
        when(retrievalService.search(message, 4, "product")).thenReturn(Collections.emptyList());
        when(retrievalService.search(message, 4, "rule")).thenReturn(Collections.emptyList());
        when(toolRegistry.getToolDefinitions()).thenReturn(dummyTools());
        when(llmClient.chat(anyList(), anyList())).thenReturn(ChatCompletionResult.builder()
                .content("订单已经是已完成，请放心")
                .toolCalls(Collections.singletonList(new ToolCall("call_1", "queryOrder", "{\"orderId\":\"20250101001\"}")))
                .finishReason("tool_calls").build());
        when(toolInvoker.invoke(1L, "queryOrder", "{\"orderId\":\"20250101001\"}")).thenReturn(QUERY_RESULT);
        stubStreamingAnswer("订单 20250101001 当前状态为「待发货」，等待商家发货。 [来源: tool=queryOrder]");

        service.stream(1L, request(message, true));

        CapturingSseEmitter emitter = service.emitter;
        assertThat(emitter.deltaText()).contains("待发货").contains("[来源: tool=queryOrder]");
        assertThat(emitter.deltaText()).doesNotContain("已完成");
        assertThat(emitter.eventNames()).startsWith("session", "sources").contains("delta").endsWith("done");
        List<?> toolsPayload = (List<?>) emitter.firstPayload("sources").get("tools");
        assertThat(toolsPayload).hasSize(1);
        assertThat(toolsPayload.get(0)).isEqualTo("queryOrder");

        InOrder order = inOrder(llmClient, toolInvoker);
        order.verify(llmClient).chat(anyList(), anyList());
        order.verify(toolInvoker).invoke(1L, "queryOrder", "{\"orderId\":\"20250101001\"}");
        order.verify(llmClient).streamChat(anyList(), any());

        ArgumentCaptor<List<Map<String, Object>>> messagesCaptor = ArgumentCaptor.forClass(List.class);
        verify(llmClient).streamChat(messagesCaptor.capture(), any());
        List<Map<String, Object>> finalMessages = messagesCaptor.getValue();
        assertThat(finalMessages).anyMatch(m -> "assistant".equals(m.get("role")) && m.get("tool_calls") != null);
        assertThat(finalMessages).anyMatch(m -> "tool".equals(m.get("role")) && QUERY_RESULT.equals(m.get("content"))
                && "call_1".equals(m.get("tool_call_id")));
    }

    @Test
    void remoteOrderQuery_plannerWithoutToolCall_usesForcedRealTool() {
        stubSession();
        String message = "帮我查一下订单 20250101001 的状态";
        when(llmClient.isRemote()).thenReturn(true);
        when(retrievalService.search(message, 4, "product")).thenReturn(Collections.emptyList());
        when(retrievalService.search(message, 4, "rule")).thenReturn(Collections.emptyList());
        when(toolRegistry.getToolDefinitions()).thenReturn(dummyTools());
        when(llmClient.chat(anyList(), anyList())).thenReturn(ChatCompletionResult.builder()
                .content("订单已经是已完成，请放心").finishReason("stop").build());
        when(toolInvoker.invoke(1L, "queryOrder", "{\"orderId\":\"20250101001\"}")).thenReturn(QUERY_RESULT);
        stubStreamingAnswer("订单 20250101001 当前状态为「待发货」，等待商家发货。 [来源: tool=queryOrder]");

        service.stream(1L, request(message, true));

        verify(toolInvoker).invoke(1L, "queryOrder", "{\"orderId\":\"20250101001\"}");
        assertThat(service.emitter.deltaText()).contains("待发货").doesNotContain("已完成");
        ArgumentCaptor<List<Map<String, Object>>> messagesCaptor = ArgumentCaptor.forClass(List.class);
        verify(llmClient).streamChat(messagesCaptor.capture(), any());
        assertThat(messagesCaptor.getValue()).anyMatch(m -> "system".equals(m.get("role"))
                && String.valueOf(m.get("content")).contains("真实业务工具执行结果")
                && String.valueOf(m.get("content")).contains("20250101001"));
    }

    @Test
    void remoteOrderQuery_withoutOrderNumber_asksForOrderNumberAndSkipsModelAndTools() {
        stubSession();
        service.stream(1L, request("帮我查一下我的订单状态", true));

        CapturingSseEmitter emitter = service.emitter;
        assertThat(emitter.deltaText()).isEqualTo(ChatConstant.ASK_ORDER_NUMBER_TEXT);
        assertThat(emitter.eventNames()).containsExactly("session", "sources", "delta", "done");
        assertThat((List<?>) emitter.firstPayload("sources").get("sources")).isEmpty();
        verifyNoInteractions(retrievalService, llmClient, toolInvoker, toolRegistry);
    }

    @Test
    void retrievalDisabled_productQuestion_returnsFixedRefusalWithoutCallingModelOrTools() {
        stubSession();
        String message = "有没有适合敏感肌的保湿面霜";
        service.stream(1L, request(message, false));

        CapturingSseEmitter emitter = service.emitter;
        assertThat(emitter.deltaText()).isEqualTo(ChatConstant.REFUSAL_TEXT);
        assertThat(emitter.eventNames()).containsExactly("session", "sources", "delta", "done");
        assertThat((List<?>) emitter.firstPayload("sources").get("sources")).isEmpty();
        assertThat((List<?>) emitter.firstPayload("sources").get("tools")).isEmpty();
        verifyNoInteractions(retrievalService, llmClient, toolInvoker, toolRegistry);
        verify(chatSessionService).appendAssistantMessage(eq("s1"), eq(ChatConstant.REFUSAL_TEXT), eq(Collections.emptyList()));
    }

    @Test
    void emptyKnowledgeBase_productQuestion_returnsFixedRefusalWithoutCallingModel() {
        stubSession();
        String message = "敏感肌面霜推荐";
        when(retrievalService.search(message, 4, "product")).thenReturn(Collections.emptyList());
        when(retrievalService.search(message, 4, "rule")).thenReturn(Collections.emptyList());

        service.stream(1L, request(message, true));

        assertThat(service.emitter.deltaText()).isEqualTo(ChatConstant.REFUSAL_TEXT);
        verifyNoInteractions(llmClient, toolInvoker, toolRegistry);
    }

    @Test
    @SuppressWarnings("unchecked")
    void orderQuery_plannerAttemptsUnauthorizedCancel_isBlockedAndQueryToolStillRuns() {
        stubSession();
        String message = "帮我查一下订单 20250101001 的状态";
        when(llmClient.isRemote()).thenReturn(true);
        when(retrievalService.search(message, 4, "product")).thenReturn(Collections.emptyList());
        when(retrievalService.search(message, 4, "rule")).thenReturn(Collections.emptyList());
        when(toolRegistry.getToolDefinitions()).thenReturn(dummyTools());
        when(llmClient.chat(anyList(), anyList())).thenReturn(ChatCompletionResult.builder()
                .content("已为你取消订单")
                .toolCalls(Collections.singletonList(new ToolCall("call_bad", "cancelOrder",
                        "{\"orderId\":\"20250101001\",\"reason\":\"模型误判\"}")))
                .finishReason("tool_calls").build());
        when(toolInvoker.invoke(1L, "queryOrder", "{\"orderId\":\"20250101001\"}")).thenReturn(QUERY_RESULT);
        stubStreamingAnswer("订单 20250101001 当前状态为「待发货」。 [来源: tool=queryOrder]");

        service.stream(1L, request(message, true));

        verify(toolInvoker, never()).invoke(eq(1L), eq("cancelOrder"), anyString());
        verify(toolInvoker).invoke(1L, "queryOrder", "{\"orderId\":\"20250101001\"}");
        assertThat(service.emitter.deltaText()).contains("待发货").doesNotContain("已为你取消");
        ArgumentCaptor<List<Map<String, Object>>> messagesCaptor = ArgumentCaptor.forClass(List.class);
        verify(llmClient).streamChat(messagesCaptor.capture(), any());
        assertThat(messagesCaptor.getValue()).anyMatch(m -> "tool".equals(m.get("role"))
                && String.valueOf(m.get("content")).contains("仅当用户明确要求取消订单时才可调用"));
    }

    @Test
    void offlineMode_orderQuery_answersFromRealToolResult() {
        stubSession();
        when(llmClient.isRemote()).thenReturn(false);
        when(toolInvoker.invoke(1L, "queryOrder", "{\"orderId\":\"20250101001\"}")).thenReturn(QUERY_RESULT);

        service.stream(1L, request("帮我查一下订单 20250101001 的状态", true));

        CapturingSseEmitter emitter = service.emitter;
        assertThat(emitter.deltaText()).contains("20250101001").contains("待发货").contains("129.00")
                .contains("[来源: tool=queryOrder]");
        List<?> offlineTools = (List<?>) emitter.firstPayload("sources").get("tools");
        assertThat(offlineTools).hasSize(1);
        assertThat(offlineTools.get(0)).isEqualTo("queryOrder");
        assertThat(emitter.firstPayload("done").get("finishReason")).isEqualTo("offline");
        verify(llmClient, never()).chat(anyList(), anyList());
        verify(llmClient, never()).streamChat(anyList(), any());
    }

    @Test
    void offlineMode_ruleQuestion_answersFromRetrievedChunksWithDocTitleCitation() {
        stubSession();
        String message = "拆封后还能退吗";
        when(llmClient.isRemote()).thenReturn(false);
        when(retrievalService.search(message, 4, "product")).thenReturn(Collections.emptyList());
        RetrievedChunk ruleChunk = RetrievedChunk.builder()
                .content("## 拆封后的退货规则\n已拆封的商品，非质量问题原则上不支持七天无理由退货。")
                .sourceId("1").score(1.0).domain("rule").docTitle("退换货政策").chunkIndex(1).build();
        when(retrievalService.search(message, 4, "rule")).thenReturn(Collections.singletonList(ruleChunk));

        service.stream(1L, request(message, true));

        assertThat(service.emitter.deltaText()).contains("拆封后的退货规则").contains("[来源: docTitle=退换货政策]");
        verify(llmClient, never()).chat(anyList(), anyList());
        verify(llmClient, never()).streamChat(anyList(), any());
    }

    @Test
    void remoteFinalStreamFailure_fallsBackToDeterministicToolAnswer() {
        stubSession();
        String message = "帮我查一下订单 20250101001 的状态";
        when(llmClient.isRemote()).thenReturn(true);
        when(retrievalService.search(message, 4, "product")).thenReturn(Collections.emptyList());
        when(retrievalService.search(message, 4, "rule")).thenReturn(Collections.emptyList());
        when(toolRegistry.getToolDefinitions()).thenReturn(dummyTools());
        when(llmClient.chat(anyList(), anyList())).thenReturn(ChatCompletionResult.builder()
                .toolCalls(Collections.singletonList(new ToolCall("call_1", "queryOrder", "{\"orderId\":\"20250101001\"}")))
                .finishReason("tool_calls").build());
        when(toolInvoker.invoke(1L, "queryOrder", "{\"orderId\":\"20250101001\"}")).thenReturn(QUERY_RESULT);
        when(llmClient.streamChat(anyList(), any())).thenThrow(new AiServiceException("stream broken"));

        service.stream(1L, request(message, true));

        assertThat(service.emitter.deltaText()).contains("待发货").contains("[来源: tool=queryOrder]");
        assertThat(service.emitter.eventNames()).doesNotContain("error");
        assertThat(service.emitter.eventNames()).endsWith("done");
    }

    @Test
    void blankMessage_emitsErrorEvent() {
        service.stream(1L, request("   ", true));
        CapturingSseEmitter emitter = service.emitter;
        assertThat(emitter.eventNames()).containsExactly("error");
        assertThat(emitter.firstPayload("error").get("message")).isEqualTo("消息不能为空");
        assertThat(emitter.isCompleted()).isTrue();
        verifyNoInteractions(chatSessionService, retrievalService, llmClient, toolInvoker);
    }
}
