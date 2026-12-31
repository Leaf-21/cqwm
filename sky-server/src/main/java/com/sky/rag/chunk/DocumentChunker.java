package com.sky.rag.chunk;

import com.sky.properties.RagProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 文档切分器：规则文档按 Markdown 标题分节 + 超长滑动窗口；商品文档按字符滑动窗口
 */
@Component
public class DocumentChunker {

    private static final Pattern HEADING_BOUNDARY = Pattern.compile("(?m)(?=^#{1,6}\\s)");

    @Autowired
    private RagProperties ragProperties;

    /**
     * 规则文档切分：优先按 Markdown 标题分节，超长节再按 chunkSize / overlap 切分
     */
    public List<String> chunkRule(String title, String content) {
        String normalized = normalize(content);
        if (!StringUtils.hasText(normalized)) {
            return Collections.emptyList();
        }
        String[] sections = HEADING_BOUNDARY.split(normalized);
        List<String> chunks = new ArrayList<>();
        for (int i = 0; i < sections.length; i++) {
            String sectionText = sections[i].trim();
            if (!StringUtils.hasText(sectionText)) {
                continue;
            }
            // 只有标题、没有正文的节（如文档主标题）并入下一节
            if (isHeadingOnly(sectionText) && i + 1 < sections.length) {
                String next = sections[i + 1].trim();
                if (StringUtils.hasText(next)) {
                    sectionText = sectionText + "\n" + next;
                    i++;
                }
            }
            if (sectionText.length() <= chunkSize()) {
                chunks.add(sectionText);
            } else {
                chunks.addAll(splitWindow(sectionText));
            }
        }
        if (chunks.isEmpty()) {
            chunks.addAll(splitWindow(normalized));
        }
        return chunks;
    }

    private boolean isHeadingOnly(String sectionText) {
        return !sectionText.contains("\n") && sectionText.matches("^#{1,6}\\s+.+$");
    }

    /**
     * 商品 SKU 文档切分
     */
    public List<String> chunkProduct(String content) {
        String normalized = normalize(content);
        if (!StringUtils.hasText(normalized)) {
            return Collections.emptyList();
        }
        return splitWindow(normalized);
    }

    public List<String> splitWindow(String text) {
        String normalized = normalize(text);
        if (!StringUtils.hasText(normalized)) {
            return Collections.emptyList();
        }
        int size = chunkSize();
        int overlap = Math.min(Math.max(0, ragProperties.getChunkOverlap()), size / 2);
        if (normalized.length() <= size) {
            return Collections.singletonList(normalized);
        }
        List<String> chunks = new ArrayList<>();
        int length = normalized.length();
        int start = 0;
        while (start < length) {
            int end = Math.min(length, start + size);
            if (end < length) {
                int minBreak = start + (int) (size * 0.6);
                int newline = normalized.lastIndexOf('\n', end - 1);
                if (newline > minBreak) {
                    end = newline + 1;
                }
            }
            String part = normalized.substring(start, end).trim();
            if (!part.isEmpty()) {
                chunks.add(part);
            }
            if (end >= length) {
                break;
            }
            int nextStart = end - overlap;
            if (nextStart <= start) {
                nextStart = start + 1;
            }
            start = nextStart;
        }
        return chunks;
    }

    private int chunkSize() {
        return ragProperties == null || ragProperties.getChunkSize() < 50 ? 400 : ragProperties.getChunkSize();
    }

    private String normalize(String content) {
        if (content == null) {
            return "";
        }
        return content.replace("\r\n", "\n").replace('\r', '\n').trim();
    }
}
