package com.sky.service.impl;

import com.sky.constant.ProductTypeConstant;
import com.sky.entity.KnowledgeChunk;
import com.sky.entity.KnowledgeDocument;
import com.sky.entity.Product;
import com.sky.entity.ProductSku;
import com.sky.exception.RetrievalBusinessException;
import com.sky.mapper.KnowledgeChunkMapper;
import com.sky.mapper.KnowledgeDocumentMapper;
import com.sky.mapper.ProductMapper;
import com.sky.mapper.ProductSkuMapper;
import com.sky.properties.RagProperties;
import com.sky.rag.chunk.DocumentChunker;
import com.sky.rag.embedding.EmbeddingClient;
import com.sky.rag.retrieval.TextTokenizer;
import com.sky.rag.vector.VectorStore;
import com.sky.vo.KnowledgeImportVO;
import com.sky.vo.ProductVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KnowledgeIndexServiceImplTest {

    @Mock
    private KnowledgeDocumentMapper knowledgeDocumentMapper;
    @Mock
    private KnowledgeChunkMapper knowledgeChunkMapper;
    @Mock
    private ProductMapper productMapper;
    @Mock
    private ProductSkuMapper productSkuMapper;
    @Mock
    private EmbeddingClient embeddingClient;
    @Mock
    private VectorStore vectorStore;

    private KnowledgeIndexServiceImpl knowledgeIndexService;

    @BeforeEach
    void setUp() {
        RagProperties properties = new RagProperties();
        properties.setChunkSize(400);
        properties.setChunkOverlap(80);
        DocumentChunker chunker = new DocumentChunker();
        ReflectionTestUtils.setField(chunker, "ragProperties", properties);

        knowledgeIndexService = new KnowledgeIndexServiceImpl();
        ReflectionTestUtils.setField(knowledgeIndexService, "knowledgeDocumentMapper", knowledgeDocumentMapper);
        ReflectionTestUtils.setField(knowledgeIndexService, "knowledgeChunkMapper", knowledgeChunkMapper);
        ReflectionTestUtils.setField(knowledgeIndexService, "productMapper", productMapper);
        ReflectionTestUtils.setField(knowledgeIndexService, "productSkuMapper", productSkuMapper);
        ReflectionTestUtils.setField(knowledgeIndexService, "documentChunker", chunker);
        ReflectionTestUtils.setField(knowledgeIndexService, "embeddingClient", embeddingClient);
        ReflectionTestUtils.setField(knowledgeIndexService, "textTokenizer", new TextTokenizer());
        ReflectionTestUtils.setField(knowledgeIndexService, "vectorStore", vectorStore);
    }

    private void stubEmbeddings(int dim) {
        when(embeddingClient.embedBatch(anyList())).thenAnswer(invocation -> {
            List<String> texts = invocation.getArgument(0);
            List<float[]> vectors = new ArrayList<>();
            for (int i = 0; i < texts.size(); i++) {
                float[] v = new float[dim];
                v[i % dim] = 1.0f;
                vectors.add(v);
            }
            return vectors;
        });
    }

    @Test
    @SuppressWarnings("unchecked")
    void importRule_chunksEmbedsPersistsAndReloadsVectorStore() {
        String content = "# 退换货政策\n\n## 拆封后的退货规则\n已拆封的商品，非质量问题原则上不支持七天无理由退货。\n\n## 退款时效\n审核通过后 1-3 个工作日原路退回。";
        stubEmbeddings(3);
        when(embeddingClient.modelName()).thenReturn("test-embedding-model");
        doAnswer(invocation -> {
            KnowledgeDocument doc = invocation.getArgument(0);
            doc.setId(10L);
            return null;
        }).when(knowledgeDocumentMapper).insert(any(KnowledgeDocument.class));

        KnowledgeImportVO result = knowledgeIndexService.importRule("退换货政策", "退换货政策.md", content);

        assertThat(result.getDocumentId()).isEqualTo(10L);
        assertThat(result.getTitle()).isEqualTo("退换货政策");
        assertThat(result.getChunkCount()).isEqualTo(2);

        ArgumentCaptor<KnowledgeDocument> docCaptor = ArgumentCaptor.forClass(KnowledgeDocument.class);
        verify(knowledgeDocumentMapper).insert(docCaptor.capture());
        assertThat(docCaptor.getValue().getDomain()).isEqualTo("rule");
        assertThat(docCaptor.getValue().getSourceType()).isEqualTo("rule_file");
        assertThat(docCaptor.getValue().getSourceId()).isNull();

        ArgumentCaptor<List<KnowledgeChunk>> chunkCaptor = ArgumentCaptor.forClass(List.class);
        verify(knowledgeChunkMapper).insertBatch(chunkCaptor.capture());
        List<KnowledgeChunk> chunks = chunkCaptor.getValue();
        assertThat(chunks).hasSize(2);
        assertThat(chunks.get(0).getDocumentId()).isEqualTo(10L);
        assertThat(chunks.get(0).getSourceId()).isEqualTo("10");
        assertThat(chunks.get(0).getDocTitle()).isEqualTo("退换货政策");
        assertThat(chunks.get(0).getChunkIndex()).isEqualTo(0);
        assertThat(chunks.get(0).getDomain()).isEqualTo("rule");
        assertThat(chunks.get(0).getEmbeddingDim()).isEqualTo(3);
        assertThat(chunks.get(0).getEmbedding()).hasSize(12);
        assertThat(chunks.get(0).getEmbeddingModel()).isEqualTo("test-embedding-model");
        assertThat(chunks.get(1).getChunkIndex()).isEqualTo(1);
        verify(vectorStore).reload();
    }

    @Test
    void importRule_invalidExtensionOrBlankContentThrows() {
        assertThatThrownBy(() -> knowledgeIndexService.importRule("t", "a.pdf", "content"))
                .isInstanceOf(RetrievalBusinessException.class).hasMessageContaining("markdown");
        assertThatThrownBy(() -> knowledgeIndexService.importRule("t", "a.md", "  "))
                .isInstanceOf(RetrievalBusinessException.class).hasMessageContaining("不能为空");
        verify(knowledgeDocumentMapper, never()).insert(any());
        verify(embeddingClient, never()).embedBatch(anyList());
    }

    @Test
    @SuppressWarnings("unchecked")
    void reindexProduct_replacesDocsForActiveSkusOnly() {
        ProductSku activeSku = ProductSku.builder().skuId(1001L).spuId(1L).name("敏感肌修护保湿面霜 50ml")
                .specJson("{\"规格\":\"50ml\"}").price(new BigDecimal("129.00")).status(1).build();
        ProductSku offShelfSku = ProductSku.builder().skuId(1002L).spuId(1L).name("敏感肌修护保湿面霜 100ml")
                .specJson("{\"规格\":\"100ml\"}").price(new BigDecimal("219.00")).status(0).build();
        Product product = Product.builder().spuId(1L).name("敏感肌修护保湿面霜").productType(ProductTypeConstant.NORMAL)
                .status(1).sellingPoint("神经酰胺修护").description("适合敏感肌的保湿面霜").build();
        ProductVO vo = ProductVO.builder().spuId(1L).name("敏感肌修护保湿面霜").categoryName("护肤美妆")
                .sellingPoint("神经酰胺修护").description("适合敏感肌的保湿面霜").status(1).build();

        when(productSkuMapper.listBySpuId(1L, null)).thenReturn(Arrays.asList(activeSku, offShelfSku));
        when(knowledgeDocumentMapper.listIdsBySourceIds("product", "product_sku", Arrays.asList("1001", "1002")))
                .thenReturn(Collections.singletonList(50L));
        when(productMapper.getById(1L)).thenReturn(product);
        when(productMapper.getVOById(1L)).thenReturn(vo);
        stubEmbeddings(4);
        when(embeddingClient.modelName()).thenReturn("test-embedding-model");
        doAnswer(invocation -> {
            KnowledgeDocument doc = invocation.getArgument(0);
            doc.setId(60L);
            return null;
        }).when(knowledgeDocumentMapper).insert(any(KnowledgeDocument.class));

        knowledgeIndexService.reindexProduct(1L);

        verify(knowledgeChunkMapper).deleteByDocumentIds(Collections.singletonList(50L));
        verify(knowledgeDocumentMapper).deleteByIds(Collections.singletonList(50L));

        ArgumentCaptor<KnowledgeDocument> docCaptor = ArgumentCaptor.forClass(KnowledgeDocument.class);
        verify(knowledgeDocumentMapper).insert(docCaptor.capture());
        assertThat(docCaptor.getValue().getDomain()).isEqualTo("product");
        assertThat(docCaptor.getValue().getSourceType()).isEqualTo("product_sku");
        assertThat(docCaptor.getValue().getSourceId()).isEqualTo("1001");
        assertThat(docCaptor.getValue().getContent()).contains("敏感肌修护保湿面霜 50ml", "护肤美妆", "神经酰胺修护");

        ArgumentCaptor<List<KnowledgeChunk>> chunkCaptor = ArgumentCaptor.forClass(List.class);
        verify(knowledgeChunkMapper).insertBatch(chunkCaptor.capture());
        assertThat(chunkCaptor.getValue()).hasSize(1);
        assertThat(chunkCaptor.getValue().get(0).getSourceId()).isEqualTo("1001");
        verify(vectorStore).reload();
    }

    @Test
    void reindexProduct_offShelfProductRemovesDocsOnly() {
        ProductSku sku = ProductSku.builder().skuId(1001L).spuId(1L).status(1).build();
        when(productSkuMapper.listBySpuId(1L, null)).thenReturn(Collections.singletonList(sku));
        when(knowledgeDocumentMapper.listIdsBySourceIds("product", "product_sku", Collections.singletonList("1001")))
                .thenReturn(Collections.singletonList(50L));
        when(productMapper.getById(1L)).thenReturn(Product.builder().spuId(1L).status(0).build());

        knowledgeIndexService.reindexProduct(1L);

        verify(knowledgeChunkMapper).deleteByDocumentIds(Collections.singletonList(50L));
        verify(knowledgeDocumentMapper).deleteByIds(Collections.singletonList(50L));
        verify(knowledgeDocumentMapper, never()).insert(any());
        verify(embeddingClient, never()).embedBatch(anyList());
        verify(vectorStore).reload();
    }

    @Test
    void removeSkuDocs_deletesDocsAndReloads() {
        when(knowledgeDocumentMapper.listIdsBySourceIds("product", "product_sku", Collections.singletonList("1001")))
                .thenReturn(Collections.singletonList(50L));

        knowledgeIndexService.removeSkuDocs(Collections.singletonList(1001L));

        verify(knowledgeChunkMapper).deleteByDocumentIds(Collections.singletonList(50L));
        verify(knowledgeDocumentMapper).deleteByIds(Collections.singletonList(50L));
        verify(vectorStore).reload();
    }

    @Test
    void deleteDocument_notFoundThrows() {
        when(knowledgeDocumentMapper.getById(99L)).thenReturn(null);
        assertThatThrownBy(() -> knowledgeIndexService.deleteDocument(99L))
                .isInstanceOf(RetrievalBusinessException.class).hasMessageContaining("不存在");
        verify(knowledgeChunkMapper, never()).deleteByDocumentId(any());
    }

    @Test
    void rebuildAllProducts_clearsOldDocsAndIndexesActiveProductSkus() {
        KnowledgeDocument old = KnowledgeDocument.builder().id(7L).title("旧文档").domain("product").build();
        when(knowledgeDocumentMapper.listByDomain("product")).thenReturn(Collections.singletonList(old));
        ProductVO normal = ProductVO.builder().spuId(1L).name("敏感肌修护保湿面霜").categoryName("护肤美妆")
                .status(1).sellingPoint("神经酰胺修护").description("适合敏感肌").build();
        ProductVO combo = ProductVO.builder().spuId(8L).name("敏感肌修护保湿套装").categoryName("人气组合")
                .status(1).description("套装").build();
        when(productMapper.listOnSale(null, ProductTypeConstant.NORMAL)).thenReturn(Collections.singletonList(normal));
        when(productMapper.listOnSale(null, ProductTypeConstant.COMBO)).thenReturn(Collections.singletonList(combo));
        ProductSku normalSku = ProductSku.builder().skuId(1001L).spuId(1L).name("50ml").price(new BigDecimal("129.00"))
                .specJson("{}").status(1).build();
        ProductSku comboSku = ProductSku.builder().skuId(2001L).spuId(8L).name("敏感肌修护保湿套装")
                .price(new BigDecimal("259.00")).specJson("{\"套餐\":\"默认\"}").status(1).build();
        when(productSkuMapper.listBySpuId(1L, 1)).thenReturn(Collections.singletonList(normalSku));
        when(productSkuMapper.listBySpuId(8L, 1)).thenReturn(Collections.singletonList(comboSku));
        stubEmbeddings(2);
        when(embeddingClient.modelName()).thenReturn("test-embedding-model");

        knowledgeIndexService.rebuildAllProducts();

        verify(knowledgeChunkMapper).deleteByDocumentIds(Collections.singletonList(7L));
        verify(knowledgeDocumentMapper).deleteByIds(Collections.singletonList(7L));
        verify(knowledgeDocumentMapper, times(2)).insert(any(KnowledgeDocument.class));
        verify(knowledgeChunkMapper, times(2)).insertBatch(anyList());
        verify(vectorStore).reload();
    }
}
