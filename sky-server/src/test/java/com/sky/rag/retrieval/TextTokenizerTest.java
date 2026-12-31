package com.sky.rag.retrieval;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TextTokenizerTest {

    private final TextTokenizer tokenizer = new TextTokenizer();

    @Test
    void tokenize_chineseBigramsAndLowercaseWords() {
        List<String> tokens = tokenizer.tokenize("敏感肌保湿面霜好用吗？Qwen3.8 API");

        assertThat(tokens).contains("敏感", "感肌", "肌保", "保湿", "湿面", "面霜", "qwen3", "api");
        assertThat(tokens).doesNotContain("吗", "的");
    }

    @Test
    void uniqueTokens_deduplicatesPreservingOrder() {
        List<String> unique = tokenizer.uniqueTokens("面霜面霜 保湿面霜 mask mask");
        assertThat(unique).containsExactly("面霜", "霜面", "保湿", "湿面", "mask");
    }

    @Test
    void terms_limitsToMaxTerms() {
        List<String> terms = tokenizer.terms("敏感肌保湿面霜", 2);
        assertThat(terms).containsExactly("敏感", "感肌");
    }

    @Test
    void tokenize_blankReturnsEmpty() {
        assertThat(tokenizer.tokenize(null)).isEmpty();
        assertThat(tokenizer.tokenize(" ？！ ")).isEmpty();
    }
}
