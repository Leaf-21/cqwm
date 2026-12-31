package com.sky.rag.embedding;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sky.exception.AiServiceException;
import com.sky.properties.AiProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

import javax.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * OpenAI 兼容 Embedding 客户端：
 * - 配置 sky.ai.api-key 时调用 {baseUrl}/embeddings（批量）
 * - 未配置时降级为确定性本地哈希向量（256 维），用于离线演示与单元测试
 */
@Component
@Slf4j
public class EmbeddingClientImpl implements EmbeddingClient {

    private static final int LOCAL_DIM = 256;

    @Autowired
    private AiProperties aiProperties;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private RestTemplate restTemplate;

    @PostConstruct
    public void init() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        long timeout = aiProperties.getEmbeddingTimeoutMs() <= 0 ? 15000L : aiProperties.getEmbeddingTimeoutMs();
        factory.setConnectTimeout((int) Math.min(timeout, 10000L));
        factory.setReadTimeout((int) Math.min(timeout, Integer.MAX_VALUE));
        this.restTemplate = new RestTemplate(factory);
    }

    @Override
    public String modelName() {
        return isRemote() ? aiProperties.getEmbeddingModel() : "local-hash-" + LOCAL_DIM;
    }

    @Override
    public boolean isRemote() {
        return aiProperties != null && aiProperties.isRemoteEnabled();
    }

    @Override
    public float[] embed(String text) {
        List<float[]> result = embedBatch(Collections.singletonList(text));
        return result.get(0);
    }

    @Override
    public List<float[]> embedBatch(List<String> texts) {
        if (CollectionUtils.isEmpty(texts)) {
            return Collections.emptyList();
        }
        if (!isRemote()) {
            List<float[]> vectors = new ArrayList<>(texts.size());
            for (String text : texts) {
                vectors.add(localHashEmbedding(text == null ? "" : text));
            }
            return vectors;
        }
        int batchSize = aiProperties.getEmbeddingBatchSize() <= 0 ? 10 : aiProperties.getEmbeddingBatchSize();
        List<float[]> vectors = new ArrayList<>(texts.size());
        for (int start = 0; start < texts.size(); start += batchSize) {
            int end = Math.min(texts.size(), start + batchSize);
            List<String> batch = texts.subList(start, end);
            vectors.addAll(remoteEmbedBatch(batch));
        }
        return vectors;
    }

    private List<float[]> remoteEmbedBatch(List<String> inputs) {
        String url = trimTrailingSlash(aiProperties.getBaseUrl()) + "/embeddings";
        try {
            Map<String, Object> body = new HashMap<>();
            body.put("model", aiProperties.getEmbeddingModel());
            body.put("input", inputs);
            body.put("encoding_format", "float");

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setBearerAuth(aiProperties.getApiKey().trim());
            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, headers);

            long start = System.currentTimeMillis();
            ResponseEntity<String> response = restTemplate.postForEntity(url, entity, String.class);
            long elapsed = System.currentTimeMillis() - start;
            if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
                throw new AiServiceException("Embedding 接口调用失败：HTTP " + response.getStatusCodeValue());
            }
            JsonNode root = objectMapper.readTree(response.getBody());
            JsonNode error = root.get("error");
            if (error != null && !error.isNull()) {
                throw new AiServiceException("Embedding 接口返回错误：" + error.path("message").asText("unknown"));
            }
            JsonNode data = root.get("data");
            if (data == null || !data.isArray() || data.size() != inputs.size()) {
                throw new AiServiceException("Embedding 接口返回数量不匹配");
            }
            List<JsonNode> items = new ArrayList<>();
            for (JsonNode item : data) {
                items.add(item);
            }
            items.sort(Comparator.comparingInt(item -> item.path("index").asInt(0)));
            List<float[]> vectors = new ArrayList<>(items.size());
            for (JsonNode item : items) {
                JsonNode embeddingNode = item.get("embedding");
                if (embeddingNode == null || !embeddingNode.isArray() || embeddingNode.size() == 0) {
                    throw new AiServiceException("Embedding 接口返回了空向量");
                }
                float[] vector = new float[embeddingNode.size()];
                for (int i = 0; i < vector.length; i++) {
                    vector[i] = (float) embeddingNode.get(i).asDouble();
                }
                vectors.add(vector);
            }
            log.debug("Embedding 批量调用成功：model={}, count={}, dim={}, elapsed={}ms",
                    aiProperties.getEmbeddingModel(), vectors.size(), vectors.get(0).length, elapsed);
            return vectors;
        } catch (AiServiceException e) {
            throw e;
        } catch (Exception e) {
            throw new AiServiceException("Embedding 接口调用异常：" + e.getMessage(), e);
        }
    }

    /**
     * 本地哈希向量：中文 2-3 gram + 英文/数字词，特征哈希到 256 维并做 L2 归一化
     */
    private float[] localHashEmbedding(String text) {
        float[] vector = new float[LOCAL_DIM];
        List<String> features = localFeatures(text.toLowerCase());
        for (String feature : features) {
            int hash = feature.hashCode();
            int index = (hash & 0x7fffffff) % LOCAL_DIM;
            int sign = (hash & 0x80000000) == 0 ? 1 : -1;
            vector[index] += sign * 1.0f;
        }
        double norm = 0.0;
        for (float value : vector) {
            norm += value * value;
        }
        if (norm <= 0.0) {
            vector[0] = 1.0f;
            return vector;
        }
        float inv = (float) (1.0 / Math.sqrt(norm));
        for (int i = 0; i < vector.length; i++) {
            vector[i] *= inv;
        }
        return vector;
    }

    private List<String> localFeatures(String text) {
        List<String> features = new ArrayList<>();
        StringBuilder cjkRun = new StringBuilder();
        StringBuilder wordRun = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (isCjk(c)) {
                flushWord(wordRun, features);
                cjkRun.append(c);
            } else if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
                flushCjk(cjkRun, features);
                wordRun.append(c);
            } else {
                flushCjk(cjkRun, features);
                flushWord(wordRun, features);
            }
        }
        flushCjk(cjkRun, features);
        flushWord(wordRun, features);
        return features;
    }

    private void flushCjk(StringBuilder run, List<String> features) {
        if (run.length() == 0) {
            return;
        }
        String s = run.toString();
        if (s.length() == 1) {
            features.add(s);
        }
        for (int n = 2; n <= 3; n++) {
            for (int i = 0; i + n <= s.length(); i++) {
                features.add(s.substring(i, i + n));
            }
        }
        run.setLength(0);
    }

    private void flushWord(StringBuilder run, List<String> features) {
        if (run.length() == 0) {
            return;
        }
        String word = run.toString();
        features.add("w:" + word);
        for (int n = 3; n <= 4; n++) {
            for (int i = 0; i + n <= word.length(); i++) {
                features.add("g:" + word.substring(i, i + n));
            }
        }
        run.setLength(0);
    }

    private boolean isCjk(char c) {
        return Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN;
    }

    private String trimTrailingSlash(String url) {
        if (!StringUtils.hasText(url)) {
            throw new AiServiceException("sky.ai.base-url 未配置");
        }
        String result = url.trim();
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }
}
