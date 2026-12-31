package com.sky.rag.vector;

import com.sky.entity.KnowledgeChunk;
import com.sky.mapper.KnowledgeChunkMapper;
import com.sky.rag.embedding.VectorCodec;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class VectorCodecAndStoreTest {

    @Test
    void vectorCodec_roundTripAndLittleEndian() {
        float[] vector = new float[]{1.0f, -0.5f, 3.25f};
        byte[] bytes = VectorCodec.encode(vector);

        assertThat(bytes).hasSize(12);
        assertThat(bytes[0]).isEqualTo((byte) 0x00);
        assertThat(bytes[4]).isEqualTo((byte) 0x00);
        assertThat(bytes[8]).isEqualTo((byte) 0x00);
        assertThat(VectorCodec.decode(bytes)).containsExactly(1.0f, -0.5f, 3.25f);
    }

    @Test
    void vectorCodec_invalidBytesThrows() {
        assertThatThrownBy(() -> VectorCodec.decode(new byte[]{1, 2, 3})).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void inMemoryVectorStore_reloadSearchFilterAndDelete() {
        KnowledgeChunkMapper mapper = mock(KnowledgeChunkMapper.class);
        KnowledgeChunk c1 = KnowledgeChunk.builder().id(1L).documentId(10L).domain("product")
                .embedding(VectorCodec.encode(new float[]{1f, 0f})).embeddingDim(2).build();
        KnowledgeChunk c2 = KnowledgeChunk.builder().id(2L).documentId(11L).domain("product")
                .embedding(VectorCodec.encode(new float[]{0.8f, 0.6f})).embeddingDim(2).build();
        KnowledgeChunk c3 = KnowledgeChunk.builder().id(3L).documentId(12L).domain("rule")
                .embedding(VectorCodec.encode(new float[]{1f, 0f})).embeddingDim(2).build();
        when(mapper.listWithEmbedding()).thenReturn(Arrays.asList(c1, c2, c3));

        InMemoryVectorStore store = new InMemoryVectorStore();
        ReflectionTestUtils.setField(store, "knowledgeChunkMapper", mapper);
        store.reload();

        assertThat(store.size("product")).isEqualTo(2);
        assertThat(store.size("rule")).isEqualTo(1);
        List<VectorHit> hits = store.search(new float[]{1f, 0f}, "product", 5);
        assertThat(hits).hasSize(2);
        assertThat(hits.get(0).getChunkId()).isEqualTo(1L);
        assertThat(hits.get(0).getScore()).isCloseTo(1.0, org.assertj.core.data.Offset.offset(1e-6));
        assertThat(hits.get(1).getChunkId()).isEqualTo(2L);

        store.deleteByDocumentIds(Collections.singletonList(10L));
        assertThat(store.size("product")).isEqualTo(1);
        assertThat(store.search(new float[]{1f, 0f}, "product", 5)).extracting(VectorHit::getChunkId)
                .containsExactly(2L);
        assertThat(store.search(new float[]{1f, 0f}, "unknown", 5)).isEmpty();
    }

    @Test
    void inMemoryVectorStore_upsertAddsVectorWithoutDb() {
        KnowledgeChunkMapper mapper = mock(KnowledgeChunkMapper.class);
        when(mapper.listWithEmbedding()).thenReturn(Collections.emptyList());
        InMemoryVectorStore store = new InMemoryVectorStore();
        ReflectionTestUtils.setField(store, "knowledgeChunkMapper", mapper);
        store.reload();
        store.upsert(Collections.singletonList(KnowledgeChunk.builder().id(9L).documentId(90L)
                .domain("rule").embedding(VectorCodec.encode(new float[]{0f, 1f})).embeddingDim(2).build()));

        assertThat(store.size("rule")).isEqualTo(1);
        assertThat(store.search(new float[]{0f, 1f}, "rule", 1)).extracting(VectorHit::getChunkId).containsExactly(9L);
    }
}
