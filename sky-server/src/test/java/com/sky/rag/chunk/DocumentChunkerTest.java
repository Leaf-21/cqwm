package com.sky.rag.chunk;

import com.sky.properties.RagProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DocumentChunkerTest {

    private DocumentChunker chunker;

    @BeforeEach
    void setUp() {
        RagProperties properties = new RagProperties();
        properties.setChunkSize(120);
        properties.setChunkOverlap(20);
        chunker = new DocumentChunker();
        ReflectionTestUtils.setField(chunker, "ragProperties", properties);
    }

    @Test
    void chunkRule_mergesHeadingOnlyTitleWithFirstSectionAndSplitsByHeading() {
        String content = "# 退换货政策\n\n## 拆封后的退货规则\n已拆封的商品，非质量问题原则上不支持七天无理由退货。\n\n## 退款时效\n审核通过后 1-3 个工作日原路退回。";
        List<String> chunks = chunker.chunkRule("退换货政策", content);

        assertThat(chunks).hasSize(2);
        assertThat(chunks.get(0)).startsWith("# 退换货政策").contains("## 拆封后的退货规则");
        assertThat(chunks.get(1)).startsWith("## 退款时效");
    }

    @Test
    void chunkProduct_longTextSplitsIntoBoundedOverlappingWindows() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 12; i++) {
            sb.append("第").append(i).append("段商品描述，敏感肌保湿修护。\n");
        }
        List<String> chunks = chunker.chunkProduct(sb.toString());

        assertThat(chunks.size()).isGreaterThan(1);
        assertThat(chunks).allMatch(c -> c.length() <= 120 && !c.trim().isEmpty());
        assertThat(chunks.get(0)).startsWith("第0段");
        assertThat(chunks.get(chunks.size() - 1)).contains("第11段");
    }

    @Test
    void chunkProduct_shortTextReturnsSingleChunk() {
        List<String> chunks = chunker.chunkProduct("商品名称：敏感肌修护保湿面霜\n价格：129.00元");
        assertThat(chunks).containsExactly("商品名称：敏感肌修护保湿面霜\n价格：129.00元");
    }

    @Test
    void chunkRule_blankReturnsEmpty() {
        assertThat(chunker.chunkRule("t", "   \n ")).isEmpty();
        assertThat(chunker.chunkRule("t", null)).isEmpty();
    }
}
