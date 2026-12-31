package com.sky.ai.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sky.exception.AiServiceException;
import com.sky.properties.AiProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;

import javax.annotation.PostConstruct;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * OpenAI 兼容 Chat Completions 客户端：
 * - 非流式：POST {baseUrl}/chat/completions（支持 tools / tool_choice）
 * - 流式：stream=true 逐行解析 SSE data 帧，仅透传 delta.content（忽略 reasoning_content）
 */
@Component
@Slf4j
public class LlmClientImpl implements LlmClient {

    @Autowired
    private AiProperties aiProperties;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private RestTemplate restTemplate;

    @PostConstruct
    public void init() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        long timeout = aiProperties.getChatTimeoutMs() <= 0 ? 60000L : aiProperties.getChatTimeoutMs();
        factory.setConnectTimeout((int) Math.min(timeout, 10000L));
        factory.setReadTimeout((int) Math.min(timeout, Integer.MAX_VALUE));
        this.restTemplate = new RestTemplate(factory);
    }

    @Override
    public boolean isRemote() {
        return aiProperties != null && aiProperties.isRemoteEnabled();
    }

    @Override
    public String modelName() {
        return aiProperties == null ? null : aiProperties.getChatModel();
    }

    @Override
    public ChatCompletionResult chat(List<Map<String, Object>> messages, List<Map<String, Object>> tools) {
        requireRemote();
        String url = endpoint("/chat/completions");
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", aiProperties.getChatModel());
            body.put("messages", messages);
            body.put("stream", false);
            if (!CollectionUtils.isEmpty(tools)) {
                body.put("tools", tools);
                body.put("tool_choice", "auto");
            }
            HttpHeaders headers = jsonHeaders();
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);
            long start = System.currentTimeMillis();
            ResponseEntity<String> response = restTemplate.postForEntity(url, entity, String.class);
            long elapsed = System.currentTimeMillis() - start;
            if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
                throw new AiServiceException("LLM 接口调用失败：HTTP " + response.getStatusCodeValue());
            }
            JsonNode root = objectMapper.readTree(response.getBody());
            throwIfError(root);
            JsonNode choice = root.path("choices").path(0);
            if (choice.isMissingNode()) {
                throw new AiServiceException("LLM 接口返回缺少 choices");
            }
            JsonNode message = choice.path("message");
            String content = message.path("content").isTextual() ? message.path("content").asText() : "";
            List<ToolCall> toolCalls = new ArrayList<>();
            JsonNode toolCallsNode = message.path("tool_calls");
            if (toolCallsNode.isArray()) {
                for (JsonNode tc : toolCallsNode) {
                    JsonNode function = tc.path("function");
                    String name = function.path("name").asText("");
                    if (!StringUtils.hasText(name)) {
                        continue;
                    }
                    JsonNode argsNode = function.path("arguments");
                    String args = argsNode.isTextual() ? argsNode.asText() : argsNode.toString();
                    toolCalls.add(new ToolCall(tc.path("id").asText(""), name, args));
                }
            }
            String finishReason = choice.path("finish_reason").asText("");
            log.debug("LLM 非流式调用完成：model={}, toolCalls={}, finishReason={}, elapsed={}ms",
                    aiProperties.getChatModel(), toolCalls.size(), finishReason, elapsed);
            return ChatCompletionResult.builder()
                    .content(content)
                    .toolCalls(toolCalls)
                    .finishReason(finishReason)
                    .build();
        } catch (AiServiceException e) {
            throw e;
        } catch (RestClientResponseException e) {
            throw new AiServiceException("LLM 接口调用失败：HTTP " + e.getRawStatusCode() + " "
                    + abbreviate(e.getResponseBodyAsString(), 300));
        } catch (Exception e) {
            throw new AiServiceException("LLM 接口调用异常：" + e.getMessage(), e);
        }
    }

    @Override
    public String streamChat(List<Map<String, Object>> messages, Consumer<String> onDelta) {
        requireRemote();
        String url = endpoint("/chat/completions");
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", aiProperties.getChatModel());
            body.put("messages", messages);
            body.put("stream", true);
            String payload = objectMapper.writeValueAsString(body);

            long start = System.currentTimeMillis();
            String fullText = restTemplate.execute(url, HttpMethod.POST, request -> {
                request.getHeaders().setContentType(MediaType.APPLICATION_JSON);
                request.getHeaders().setAccept(java.util.Collections.singletonList(MediaType.TEXT_EVENT_STREAM));
                request.getHeaders().setBearerAuth(aiProperties.getApiKey().trim());
                byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
                request.getHeaders().setContentLength(bytes.length);
                request.getBody().write(bytes);
            }, response -> {
                StringBuilder full = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(response.getBody(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        String trimmed = line.trim();
                        if (!trimmed.startsWith("data:")) {
                            continue;
                        }
                        String data = trimmed.substring(5).trim();
                        if (data.isEmpty()) {
                            continue;
                        }
                        if ("[DONE]".equals(data)) {
                            break;
                        }
                        JsonNode frame = objectMapper.readTree(data);
                        throwIfError(frame);
                        JsonNode choices = frame.path("choices");
                        if (!choices.isArray() || choices.size() == 0) {
                            continue;
                        }
                        JsonNode delta = choices.get(0).path("delta");
                        JsonNode contentNode = delta.path("content");
                        if (contentNode.isTextual()) {
                            String deltaText = contentNode.asText("");
                            if (!deltaText.isEmpty()) {
                                full.append(deltaText);
                                onDelta.accept(deltaText);
                            }
                        }
                        // 忽略 reasoning_content（qwen3.8-flash 思考过程不对外透传）
                    }
                }
                return full.toString();
            });
            long elapsed = System.currentTimeMillis() - start;
            log.debug("LLM 流式调用完成：model={}, chars={}, elapsed={}ms",
                    aiProperties.getChatModel(), fullText == null ? 0 : fullText.length(), elapsed);
            return fullText == null ? "" : fullText;
        } catch (AiServiceException e) {
            throw e;
        } catch (RestClientResponseException e) {
            throw new AiServiceException("LLM 流式调用失败：HTTP " + e.getRawStatusCode() + " "
                    + abbreviate(e.getResponseBodyAsString(), 300));
        } catch (Exception e) {
            Throwable cause = e.getCause();
            if (cause instanceof AiServiceException) {
                throw (AiServiceException) cause;
            }
            throw new AiServiceException("LLM 流式调用异常：" + e.getMessage(), e);
        }
    }

    private void throwIfError(JsonNode root) {
        JsonNode error = root.path("error");
        if (!error.isMissingNode() && !error.isNull()) {
            String msg = error.isObject() ? error.path("message").asText(error.toString()) : error.asText();
            throw new AiServiceException("LLM 接口返回错误：" + msg);
        }
    }

    private HttpHeaders jsonHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(aiProperties.getApiKey().trim());
        return headers;
    }

    private void requireRemote() {
        if (!isRemote()) {
            throw new AiServiceException("AI_API_KEY 未配置，无法调用远程对话模型");
        }
    }

    private String endpoint(String path) {
        String base = aiProperties.getBaseUrl();
        if (!StringUtils.hasText(base)) {
            throw new AiServiceException("sky.ai.base-url 未配置");
        }
        String trimmed = base.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed + path;
    }

    private String abbreviate(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max) + "...";
    }
}
