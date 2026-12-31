package com.sky.rag.vector;

import com.sky.entity.KnowledgeChunk;
import com.sky.mapper.KnowledgeChunkMapper;
import com.sky.rag.embedding.VectorCodec;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import javax.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 内存向量索引 + MySQL knowledge_chunk.embedding LONGBLOB 持久化
 */
@Component
@Slf4j
public class InMemoryVectorStore implements VectorStore {

    @Autowired
    private KnowledgeChunkMapper knowledgeChunkMapper;

    private volatile Map<Long, Entry> index = Collections.emptyMap();

    @AllArgsConstructor
    private static class Entry {
        private final Long chunkId;
        private final Long documentId;
        private final String domain;
        private final float[] vector;
    }

    @PostConstruct
    public void init() {
        try {
            reload();
        } catch (Exception e) {
            log.warn("启动加载向量索引失败，将在知识库重建时重试：{}", e.getMessage());
        }
    }

    @Override
    public synchronized void reload() {
        List<KnowledgeChunk> rows = knowledgeChunkMapper.listWithEmbedding();
        Map<Long, Entry> next = new HashMap<>();
        int skipped = 0;
        if (!CollectionUtils.isEmpty(rows)) {
            for (KnowledgeChunk row : rows) {
                try {
                    float[] vector = VectorCodec.decode(row.getEmbedding());
                    if (vector.length == 0) {
                        skipped++;
                        continue;
                    }
                    next.put(row.getId(), new Entry(row.getId(), row.getDocumentId(), row.getDomain(), vector));
                } catch (Exception e) {
                    skipped++;
                    log.warn("跳过非法向量片段 id={}：{}", row.getId(), e.getMessage());
                }
            }
        }
        this.index = Collections.unmodifiableMap(next);
        log.info("向量索引加载完成：total={}, skipped={}", next.size(), skipped);
    }

    @Override
    public synchronized void upsert(List<KnowledgeChunk> chunks) {
        if (CollectionUtils.isEmpty(chunks)) {
            return;
        }
        Map<Long, Entry> next = new HashMap<>(index);
        for (KnowledgeChunk chunk : chunks) {
            if (chunk.getId() == null || chunk.getEmbedding() == null) {
                continue;
            }
            try {
                float[] vector = VectorCodec.decode(chunk.getEmbedding());
                if (vector.length > 0) {
                    next.put(chunk.getId(), new Entry(chunk.getId(), chunk.getDocumentId(), chunk.getDomain(), vector));
                }
            } catch (Exception e) {
                log.warn("忽略非法向量片段 id={}：{}", chunk.getId(), e.getMessage());
            }
        }
        this.index = Collections.unmodifiableMap(next);
    }

    @Override
    public synchronized void deleteByDocumentIds(List<Long> documentIds) {
        if (CollectionUtils.isEmpty(documentIds)) {
            return;
        }
        Set<Long> removed = new HashSet<>(documentIds);
        Map<Long, Entry> next = new HashMap<>();
        for (Map.Entry<Long, Entry> e : index.entrySet()) {
            if (!removed.contains(e.getValue().documentId)) {
                next.put(e.getKey(), e.getValue());
            }
        }
        this.index = Collections.unmodifiableMap(next);
    }

    @Override
    public List<VectorHit> search(float[] queryVector, String domain, int limit) {
        if (queryVector == null || queryVector.length == 0 || limit <= 0) {
            return Collections.emptyList();
        }
        double queryNorm = norm(queryVector);
        if (queryNorm <= 0.0) {
            return Collections.emptyList();
        }
        List<VectorHit> hits = new ArrayList<>();
        for (Entry entry : index.values()) {
            if (!entry.domain.equals(domain) || entry.vector.length != queryVector.length) {
                continue;
            }
            double vectorNorm = norm(entry.vector);
            if (vectorNorm <= 0.0) {
                continue;
            }
            double dot = 0.0;
            for (int i = 0; i < queryVector.length; i++) {
                dot += queryVector[i] * entry.vector[i];
            }
            double score = dot / (queryNorm * vectorNorm);
            if (!Double.isNaN(score) && !Double.isInfinite(score)) {
                hits.add(new VectorHit(entry.chunkId, score));
            }
        }
        hits.sort(Comparator.comparingDouble(VectorHit::getScore).reversed()
                .thenComparing(VectorHit::getChunkId));
        if (hits.size() > limit) {
            return new ArrayList<>(hits.subList(0, limit));
        }
        return hits;
    }

    @Override
    public int size(String domain) {
        int count = 0;
        for (Entry entry : index.values()) {
            if (entry.domain.equals(domain)) {
                count++;
            }
        }
        return count;
    }

    private double norm(float[] vector) {
        double sum = 0.0;
        for (float v : vector) {
            sum += v * v;
        }
        return Math.sqrt(sum);
    }
}
