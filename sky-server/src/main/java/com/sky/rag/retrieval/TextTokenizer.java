package com.sky.rag.retrieval;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 轻量分词器：连续汉字取二元组、英文/数字按小写词切分，并过滤常见停用词
 */
@Component
public class TextTokenizer {

    private static final Set<String> STOP_WORDS = new HashSet<>(Arrays.asList(
            "的", "了", "吗", "呢", "是", "在", "和", "与", "及", "有", "能", "还", "后", "也", "都", "就",
            "请问", "怎么", "如何", "可以", "是否", "一下", "这个", "那个", "哪些", "什么", "有没有",
            "the", "a", "an", "is", "are", "was", "were", "of", "to", "and", "or", "for", "in", "on",
            "do", "does", "did", "can", "could", "i", "my", "me", "you", "your", "it", "this", "that"
    ));

    /**
     * 保留重复词项（用于计算文档词频）
     */
    public List<String> tokenize(String text) {
        if (text == null || text.isEmpty()) {
            return Collections.emptyList();
        }
        String lower = text.toLowerCase(Locale.ROOT);
        List<String> tokens = new ArrayList<>();
        StringBuilder cjkRun = new StringBuilder();
        StringBuilder wordRun = new StringBuilder();
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (isCjk(c)) {
                flushWord(wordRun, tokens);
                cjkRun.append(c);
            } else if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
                flushCjk(cjkRun, tokens);
                wordRun.append(c);
            } else {
                flushCjk(cjkRun, tokens);
                flushWord(wordRun, tokens);
            }
        }
        flushCjk(cjkRun, tokens);
        flushWord(wordRun, tokens);
        return tokens;
    }

    /**
     * 去重词项（保持出现顺序）
     */
    public List<String> uniqueTokens(String text) {
        return new ArrayList<>(new LinkedHashSet<>(tokenize(text)));
    }

    /**
     * 取查询词项，最多 maxTerms 个
     */
    public List<String> terms(String query, int maxTerms) {
        List<String> unique = uniqueTokens(query);
        int limit = maxTerms <= 0 ? 8 : maxTerms;
        if (unique.size() > limit) {
            return new ArrayList<>(unique.subList(0, limit));
        }
        return unique;
    }

    private void flushCjk(StringBuilder run, List<String> tokens) {
        if (run.length() == 0) {
            return;
        }
        String s = run.toString();
        if (s.length() == 1) {
            addIfNotStopWord(s, tokens);
        } else {
            for (int i = 0; i + 2 <= s.length(); i++) {
                addIfNotStopWord(s.substring(i, i + 2), tokens);
            }
        }
        run.setLength(0);
    }

    private void flushWord(StringBuilder run, List<String> tokens) {
        if (run.length() == 0) {
            return;
        }
        addIfNotStopWord(run.toString(), tokens);
        run.setLength(0);
    }

    private void addIfNotStopWord(String token, List<String> tokens) {
        if (token.length() > 0 && !STOP_WORDS.contains(token)) {
            tokens.add(token);
        }
    }

    private boolean isCjk(char c) {
        return Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN;
    }
}
