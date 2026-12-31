package com.sky.rag.vector;

import com.sky.entity.KnowledgeChunk;

import java.util.List;

/**
 * 向量存储 SPI：当前实现为内存索引 + MySQL BLOB 持久化，后续可替换为 Redis Vector / Milvus
 */
public interface VectorStore {

    /**
     * 从持久化存储全量重建内存索引
     */
    void reload();

    /**
     * 写入/覆盖片段向量
     */
    void upsert(List<KnowledgeChunk> chunks);

    /**
     * 按文档删除向量
     */
    void deleteByDocumentIds(List<Long> documentIds);

    /**
     * 按域做余弦相似度召回，返回降序 Top-N
     */
    List<VectorHit> search(float[] queryVector, String domain, int limit);

    /**
     * 某域当前索引的向量数量
     */
    int size(String domain);
}
