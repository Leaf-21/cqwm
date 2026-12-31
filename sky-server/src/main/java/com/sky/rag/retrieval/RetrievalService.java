package com.sky.rag.retrieval;

import com.sky.vo.RetrievedChunk;

import java.util.List;

/**
 * 检索服务抽象：后续可替换为 Redis Vector / Milvus 等实现
 */
public interface RetrievalService {

    /**
     * 混合检索（dense + BM25，加权 RRF 融合）
     *
     * @param query  自然语言查询
     * @param topK   返回数量，空或 <=0 时使用 sky.rag.top-k
     * @param domain product / rule
     */
    List<RetrievedChunk> search(String query, Integer topK, String domain);
}
