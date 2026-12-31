package com.sky.rag.retrieval;

import com.sky.entity.KnowledgeChunk;
import com.sky.exception.AiServiceException;
import com.sky.exception.RetrievalBusinessException;
import com.sky.mapper.KnowledgeChunkMapper;
import com.sky.properties.RagProperties;
import com.sky.rag.embedding.EmbeddingClient;
import com.sky.rag.vector.VectorHit;
import com.sky.rag.vector.VectorStore;
import com.sky.vo.RetrievedChunk;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HybridRetrievalServiceImplTest {

    @Mock
    private EmbeddingClient embeddingClient;
    @Mock
    private VectorStore vectorStore;
    @Mock
    private KnowledgeChunkMapper knowledgeChunkMapper;

    private HybridRetrievalServiceImpl retrievalService;

    @BeforeEach
    void setUp() {
        TextTokenizer tokenizer = new TextTokenizer();
        Bm25Scorer bm25Scorer = new Bm25Scorer();
        ReflectionTestUtils.setField(bm25Scorer, "textTokenizer", tokenizer);

        retrievalService = new HybridRetrievalServiceImpl();
        ReflectionTestUtils.setField(retrievalService, "embeddingClient", embeddingClient);
        ReflectionTestUtils.setField(retrievalService, "vectorStore", vectorStore);
        ReflectionTestUtils.setField(retrievalService, "knowledgeChunkMapper", knowledgeChunkMapper);
        ReflectionTestUtils.setField(retrievalService, "textTokenizer", tokenizer);
        ReflectionTestUtils.setField(retrievalService, "bm25Scorer", bm25Scorer);
        ReflectionTestUtils.setField(retrievalService, "ragProperties", new RagProperties());
    }

    private KnowledgeChunk chunk(long id, String domain, String sourceId, String title, int index, String content) {
        return KnowledgeChunk.builder().id(id).documentId(id * 10).domain(domain).sourceId(sourceId)
                .docTitle(title).chunkIndex(index).content(content).build();
    }

    @Test
    void search_fusesDenseAndSparseWithWeightedRrf() {
        KnowledgeChunk cream = chunk(1L, "product", "1001", "敏感肌修护保湿面霜", 0,
                "商品名称：敏感肌修护保湿面霜 50ml 商品卖点：敏感肌可用 保湿面霜 修护屏障");
        KnowledgeChunk cleanser = chunk(2L, "product", "1003", "氨基酸温和洁面乳", 0,
                "商品名称：氨基酸温和洁面乳 120ml 商品卖点：氨基酸表活 温和清洁");
        when(knowledgeChunkMapper.listTextByDomain("product")).thenReturn(Arrays.asList(cream, cleanser));
        when(vectorStore.size("product")).thenReturn(2);
        when(embeddingClient.embed(anyString())).thenReturn(new float[]{1f, 0f});
        when(vectorStore.search(any(float[].class), eq("product"), anyInt()))
                .thenReturn(Arrays.asList(new VectorHit(2L, 0.90), new VectorHit(1L, 0.80)));
        when(knowledgeChunkMapper.searchIdsByKeywords(eq("product"), anyList()))
                .thenReturn(Arrays.asList(1L, 2L));

        List<RetrievedChunk> results = retrievalService.search("敏感肌保湿面霜", 3, "product");

        assertThat(results).isNotEmpty();
        RetrievedChunk top = results.get(0);
        assertThat(top.getSourceId()).isEqualTo("1001");
        assertThat(top.getDomain()).isEqualTo("product");
        assertThat(top.getDocTitle()).isEqualTo("敏感肌修护保湿面霜");
        assertThat(top.getChunkIndex()).isEqualTo(0);
        assertThat(top.getScore()).isGreaterThan(0.9);
        assertThat(top.getContent()).contains("敏感肌可用");
    }

    @Test
    void search_denseFailureFallsBackToKeywordOnly() {
        KnowledgeChunk rule = chunk(5L, "rule", "1", "退换货政策", 1,
                "## 拆封后的退货规则 已拆封的商品，非质量问题原则上不支持七天无理由退货。");
        when(knowledgeChunkMapper.listTextByDomain("rule")).thenReturn(Collections.singletonList(rule));
        when(vectorStore.size("rule")).thenReturn(1);
        when(embeddingClient.embed(anyString())).thenThrow(new AiServiceException("embedding unavailable"));
        when(knowledgeChunkMapper.searchIdsByKeywords(eq("rule"), anyList()))
                .thenReturn(Collections.singletonList(5L));

        List<RetrievedChunk> results = retrievalService.search("拆封后还能退吗", 3, "rule");

        assertThat(results).hasSize(1);
        assertThat(results.get(0).getSourceId()).isEqualTo("1");
        assertThat(results.get(0).getDocTitle()).isEqualTo("退换货政策");
        assertThat(results.get(0).getScore()).isBetween(0.3, 0.5);
    }

    @Test
    void search_belowThresholdsReturnsEmpty() {
        KnowledgeChunk doc = chunk(1L, "product", "1001", "面霜", 0, "商品名称：敏感肌修护保湿面霜");
        when(vectorStore.size("product")).thenReturn(1);
        when(knowledgeChunkMapper.listTextByDomain("product")).thenReturn(Collections.singletonList(doc));
        when(embeddingClient.embed(anyString())).thenReturn(new float[]{1f, 0f});
        when(vectorStore.search(any(float[].class), eq("product"), anyInt()))
                .thenReturn(Collections.singletonList(new VectorHit(1L, 0.05)));
        when(knowledgeChunkMapper.searchIdsByKeywords(eq("product"), anyList())).thenReturn(Collections.emptyList());

        assertThat(retrievalService.search("敏感肌保湿面霜", 3, "product")).isEmpty();
    }

    @Test
    void search_emptyKnowledgeBaseReturnsEmptyWithoutEmbedding() {
        when(knowledgeChunkMapper.listTextByDomain("rule")).thenReturn(Collections.emptyList());

        assertThat(retrievalService.search("拆封后还能退吗", 3, "rule")).isEmpty();
        verify(vectorStore, never()).search(any(), anyString(), anyInt());
        verify(embeddingClient, never()).embed(anyString());
    }

    @Test
    void search_invalidRequestThrowsBusinessException() {
        assertThatThrownBy(() -> retrievalService.search(" ", 3, "rule"))
                .isInstanceOf(RetrievalBusinessException.class).hasMessageContaining("不能为空");
        assertThatThrownBy(() -> retrievalService.search("面霜", 3, "other"))
                .isInstanceOf(RetrievalBusinessException.class).hasMessageContaining("domain");
        assertThatThrownBy(() -> retrievalService.search("面霜", 3, null))
                .isInstanceOf(RetrievalBusinessException.class).hasMessageContaining("domain");
    }
}
