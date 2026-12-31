package com.sky.rag.retrieval;

import com.sky.entity.KnowledgeChunk;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class Bm25ScorerTest {

    private TextTokenizer tokenizer;
    private Bm25Scorer scorer;

    @BeforeEach
    void setUp() {
        tokenizer = new TextTokenizer();
        scorer = new Bm25Scorer();
        ReflectionTestUtils.setField(scorer, "textTokenizer", tokenizer);
    }

    private KnowledgeChunk doc(long id, String content) {
        return KnowledgeChunk.builder().id(id).content(content).build();
    }

    @Test
    void score_relevantDocumentOutranksUnrelatedDocuments() {
        List<KnowledgeChunk> docs = Arrays.asList(
                doc(1L, "拆封后的退货规则：已拆封的商品非质量问题不支持七天无理由退货，质量问题可申请退货。"),
                doc(2L, "物流说明：支付成功后 48 小时内发货，默认包邮。"),
                doc(3L, "优惠规则：组合套餐不叠加单品优惠券。"));
        List<String> terms = tokenizer.terms("拆封后还能退吗", 8);

        Map<Long, Double> scores = scorer.score(docs, Arrays.asList(1L, 2L, 3L), terms);

        assertThat(scores).containsKey(1L);
        assertThat(scores.get(1L)).isGreaterThan(scores.getOrDefault(2L, 0.0));
        assertThat(scores.get(1L)).isGreaterThan(scores.getOrDefault(3L, 0.0));
    }

    @Test
    void score_noOverlapReturnsEmpty() {
        List<KnowledgeChunk> docs = Arrays.asList(doc(1L, "物流说明：48 小时内发货"));
        Map<Long, Double> scores = scorer.score(docs, Arrays.asList(1L), tokenizer.terms("退换货", 8));
        assertThat(scores).isEmpty();
    }

    @Test
    void score_emptyInputsReturnEmpty() {
        assertThat(scorer.score(Arrays.asList(doc(1L, "abc")), Arrays.asList(1L), Arrays.asList())).isEmpty();
        assertThat(scorer.score(Arrays.asList(), Arrays.asList(1L), Arrays.asList("abc"))).isEmpty();
    }
}
