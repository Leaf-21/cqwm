package com.sky.rag.retrieval;

import com.sky.entity.KnowledgeChunk;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Okapi BM25 打分（k1=1.5, b=0.75）
 */
@Component
public class Bm25Scorer {

    private static final double K1 = 1.5;
    private static final double B = 0.75;

    @Autowired
    private TextTokenizer textTokenizer;

    /**
     * 在全量域文档上统计 df/avgdl，对候选文档集合打分
     */
    public Map<Long, Double> score(List<KnowledgeChunk> allDocs, Collection<Long> candidateIds, List<String> queryTerms) {
        if (CollectionUtils.isEmpty(allDocs) || CollectionUtils.isEmpty(candidateIds) || CollectionUtils.isEmpty(queryTerms)) {
            return Collections.emptyMap();
        }
        Set<Long> candidateSet = new HashSet<>(candidateIds);
        int n = allDocs.size();
        Map<Long, Map<String, Integer>> docTermFreq = new HashMap<>();
        Map<Long, Integer> docLengths = new HashMap<>();
        Map<String, Integer> df = new HashMap<>();
        long totalLength = 0L;

        for (KnowledgeChunk doc : allDocs) {
            List<String> tokens = textTokenizer.tokenize(doc.getContent());
            docLengths.put(doc.getId(), tokens.size());
            totalLength += tokens.size();
            Map<String, Integer> tf = new HashMap<>();
            for (String token : tokens) {
                tf.merge(token, 1, Integer::sum);
            }
            docTermFreq.put(doc.getId(), tf);
            for (String term : queryTerms) {
                if (tf.containsKey(term)) {
                    df.merge(term, 1, Integer::sum);
                }
            }
        }
        double avgdl = n == 0 ? 0.0 : (double) totalLength / n;
        if (avgdl <= 0.0) {
            return Collections.emptyMap();
        }

        Map<Long, Double> scores = new HashMap<>();
        for (Long docId : candidateSet) {
            Map<String, Integer> tfMap = docTermFreq.get(docId);
            if (tfMap == null) {
                continue;
            }
            int dl = docLengths.getOrDefault(docId, 0);
            double score = 0.0;
            for (String term : queryTerms) {
                int docFreq = df.getOrDefault(term, 0);
                if (docFreq == 0) {
                    continue;
                }
                int tf = tfMap.getOrDefault(term, 0);
                if (tf == 0) {
                    continue;
                }
                double idf = Math.log(1.0 + (n - docFreq + 0.5) / (docFreq + 0.5));
                double denom = tf + K1 * (1.0 - B + B * dl / avgdl);
                score += idf * (tf * (K1 + 1.0)) / denom;
            }
            if (score > 0.0) {
                scores.put(docId, score);
            }
        }
        return scores;
    }
}
