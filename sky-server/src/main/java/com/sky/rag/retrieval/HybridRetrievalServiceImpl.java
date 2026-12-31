package com.sky.rag.retrieval;

import com.sky.constant.RetrievalDomainConstant;
import com.sky.entity.KnowledgeChunk;
import com.sky.exception.RetrievalBusinessException;
import com.sky.mapper.KnowledgeChunkMapper;
import com.sky.properties.RagProperties;
import com.sky.rag.embedding.EmbeddingClient;
import com.sky.rag.vector.VectorHit;
import com.sky.rag.vector.VectorStore;
import com.sky.vo.RetrievedChunk;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 混合检索：
 * 1) dense：Embedding 余弦相似度
 * 2) sparse：MySQL LIKE 候选召回 + BM25 打分
 * 3) 加权 RRF 融合并归一化到 0~1，阈值过滤后返回 topK
 */
@Service
@Slf4j
public class HybridRetrievalServiceImpl implements RetrievalService {

    @Autowired
    private EmbeddingClient embeddingClient;

    @Autowired
    private VectorStore vectorStore;

    @Autowired
    private KnowledgeChunkMapper knowledgeChunkMapper;

    @Autowired
    private TextTokenizer textTokenizer;

    @Autowired
    private Bm25Scorer bm25Scorer;

    @Autowired
    private RagProperties ragProperties;

    @Override
    public List<RetrievedChunk> search(String query, Integer topK, String domain) {
        if (!StringUtils.hasText(query)) {
            throw new RetrievalBusinessException("检索查询不能为空");
        }
        if (!RetrievalDomainConstant.isValid(domain)) {
            throw new RetrievalBusinessException("domain 仅支持 product 或 rule");
        }
        String trimmedQuery = query.trim();
        int limit = normalizeTopK(topK);
        int candidateLimit = Math.max(limit * Math.max(1, ragProperties.getCandidateMultiplier()), limit * 2);

        List<KnowledgeChunk> allDocs = knowledgeChunkMapper.listTextByDomain(domain);
        if (CollectionUtils.isEmpty(allDocs)) {
            return Collections.emptyList();
        }
        Map<Long, KnowledgeChunk> docMap = allDocs.stream()
                .collect(Collectors.toMap(KnowledgeChunk::getId, Function.identity(), (a, b) -> a));

        // ---------- 1. Dense 召回 ----------
        Map<Long, Integer> denseRank = new HashMap<>();
        if (vectorStore.size(domain) > 0) {
            try {
                float[] queryVector = embeddingClient.embed(trimmedQuery);
                List<VectorHit> hits = vectorStore.search(queryVector, domain, candidateLimit);
                int rank = 0;
                for (VectorHit hit : hits) {
                    if (!docMap.containsKey(hit.getChunkId())) {
                        continue;
                    }
                    if (hit.getScore() < ragProperties.getMinDenseScore()) {
                        continue;
                    }
                    rank++;
                    denseRank.putIfAbsent(hit.getChunkId(), rank);
                }
            } catch (Exception e) {
                // 向量服务不可用时降级为仅关键词召回，不中断检索
                log.warn("Dense 召回失败，降级为关键词召回：{}", e.getMessage());
            }
        }

        // ---------- 2. Sparse / BM25 召回 ----------
        Map<Long, Integer> sparseRank = new HashMap<>();
        List<String> terms = textTokenizer.terms(trimmedQuery, ragProperties.getMaxQueryTerms());
        if (!terms.isEmpty()) {
            List<Long> candidateIds = knowledgeChunkMapper.searchIdsByKeywords(domain, terms);
            if (!CollectionUtils.isEmpty(candidateIds)) {
                List<Long> enabledCandidates = candidateIds.stream()
                        .filter(docMap::containsKey)
                        .collect(Collectors.toList());
                Map<Long, Double> bm25Scores = bm25Scorer.score(allDocs, enabledCandidates, terms);
                List<Map.Entry<Long, Double>> sorted = bm25Scores.entrySet().stream()
                        .filter(e -> e.getValue() != null && e.getValue() > 0.0)
                        .sorted(Map.Entry.<Long, Double>comparingByValue().reversed()
                                .thenComparing(Map.Entry.comparingByKey()))
                        .limit(candidateLimit)
                        .collect(Collectors.toList());
                int rank = 0;
                for (Map.Entry<Long, Double> e : sorted) {
                    rank++;
                    sparseRank.putIfAbsent(e.getKey(), rank);
                }
            }
        }

        // ---------- 3. 加权 RRF 融合 ----------
        if (denseRank.isEmpty() && sparseRank.isEmpty()) {
            return Collections.emptyList();
        }
        double denseWeight = Math.max(0.0, ragProperties.getDenseWeight());
        double sparseWeight = Math.max(0.0, ragProperties.getSparseWeight());
        if (denseWeight + sparseWeight <= 0.0) {
            denseWeight = 0.6;
            sparseWeight = 0.4;
        }
        int rrfK = Math.max(1, ragProperties.getRrfK());
        double maxPossible = (denseWeight + sparseWeight) / (rrfK + 1.0);

        Set<Long> union = new LinkedHashSet<>();
        union.addAll(denseRank.keySet());
        union.addAll(sparseRank.keySet());

        List<RetrievedChunk> results = new ArrayList<>();
        for (Long chunkId : union) {
            double rrf = 0.0;
            if (denseRank.containsKey(chunkId)) {
                rrf += denseWeight / (rrfK + denseRank.get(chunkId));
            }
            if (sparseRank.containsKey(chunkId)) {
                rrf += sparseWeight / (rrfK + sparseRank.get(chunkId));
            }
            double normalizedScore = maxPossible <= 0.0 ? 0.0 : rrf / maxPossible;
            if (normalizedScore < ragProperties.getMinFusedScore()) {
                continue;
            }
            KnowledgeChunk chunk = docMap.get(chunkId);
            if (chunk == null) {
                continue;
            }
            results.add(RetrievedChunk.builder()
                    .content(chunk.getContent())
                    .sourceId(chunk.getSourceId())
                    .score(round4(normalizedScore))
                    .domain(chunk.getDomain())
                    .docTitle(chunk.getDocTitle())
                    .chunkIndex(chunk.getChunkIndex())
                    .build());
        }
        results.sort(Comparator.comparing(RetrievedChunk::getScore).reversed()
                .thenComparing(item -> item.getSourceId() == null ? "" : item.getSourceId())
                .thenComparing(item -> item.getChunkIndex() == null ? 0 : item.getChunkIndex()));
        if (results.size() > limit) {
            return new ArrayList<>(results.subList(0, limit));
        }
        return results;
    }

    private int normalizeTopK(Integer topK) {
        int defaultTopK = ragProperties.getTopK() <= 0 ? 5 : ragProperties.getTopK();
        int value = topK == null || topK <= 0 ? defaultTopK : topK;
        return Math.min(value, 20);
    }

    private double round4(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }
}
