package com.sky.rag.embedding;

import com.sky.properties.AiProperties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpEntity;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EmbeddingClientImplTest {

    @Test
    void localFallback_returnsDeterministicNormalizedVectors() {
        AiProperties properties = new AiProperties();
        properties.setApiKey("");
        EmbeddingClientImpl client = new EmbeddingClientImpl();
        ReflectionTestUtils.setField(client, "aiProperties", properties);
        client.init();

        assertThat(client.isRemote()).isFalse();
        assertThat(client.modelName()).isEqualTo("local-hash-256");
        float[] a = client.embed("敏感肌修护保湿面霜");
        float[] b = client.embed("敏感肌修护保湿面霜");
        float[] c = client.embed("蓝牙主动降噪耳机");

        assertThat(a).hasSize(256);
        assertThat(a).containsExactly(b);
        assertThat(cosine(a, c)).isLessThan(cosine(a, b));
        assertThat(norm(a)).isCloseTo(1.0, org.assertj.core.data.Offset.offset(1e-4));
    }

    @Test
    @SuppressWarnings("unchecked")
    void remoteClient_postsToEmbeddingsAndSortsByIndex() {
        AiProperties properties = new AiProperties();
        properties.setApiKey("test-key");
        properties.setBaseUrl("https://example.test/v1/");
        properties.setEmbeddingModel("qwen3.7-text-embedding-flash");
        properties.setEmbeddingBatchSize(10);

        EmbeddingClientImpl client = new EmbeddingClientImpl();
        ReflectionTestUtils.setField(client, "aiProperties", properties);
        client.init();

        RestTemplate restTemplate = mock(RestTemplate.class);
        ReflectionTestUtils.setField(client, "restTemplate", restTemplate);
        String json = "{\"data\":[{\"index\":1,\"embedding\":[0.0,1.0]},{\"index\":0,\"embedding\":[1.0,0.0]}]}";
        when(restTemplate.postForEntity(anyString(), any(HttpEntity.class), eq(String.class)))
                .thenReturn(ResponseEntity.ok(json));

        List<float[]> vectors = client.embedBatch(Arrays.asList("文本A", "文本B"));

        assertThat(client.isRemote()).isTrue();
        assertThat(client.modelName()).isEqualTo("qwen3.7-text-embedding-flash");
        assertThat(vectors).hasSize(2);
        assertThat(vectors.get(0)).containsExactly(1.0f, 0.0f);
        assertThat(vectors.get(1)).containsExactly(0.0f, 1.0f);

        ArgumentCaptor<String> urlCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<HttpEntity> entityCaptor = ArgumentCaptor.forClass(HttpEntity.class);
        verify(restTemplate).postForEntity(urlCaptor.capture(), entityCaptor.capture(), eq(String.class));
        assertThat(urlCaptor.getValue()).isEqualTo("https://example.test/v1/embeddings");
        assertThat(entityCaptor.getValue().getHeaders().getFirst("Authorization")).isEqualTo("Bearer test-key");
    }

    private double cosine(float[] a, float[] b) {
        double dot = 0.0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
        }
        return dot / (norm(a) * norm(b));
    }

    private double norm(float[] v) {
        double sum = 0.0;
        for (float x : v) {
            sum += x * x;
        }
        return Math.sqrt(sum);
    }
}
