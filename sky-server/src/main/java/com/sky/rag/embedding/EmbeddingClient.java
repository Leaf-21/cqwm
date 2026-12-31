package com.sky.rag.embedding;

import java.util.List;

/**
 * 文本向量化客户端
 */
public interface EmbeddingClient {

    /**
     * 当前生效的向量模型名；离线模式为 local-hash-256
     */
    String modelName();

    /**
     * 是否配置了远程 Embedding 服务
     */
    boolean isRemote();

    /**
     * 单条文本向量化
     */
    float[] embed(String text);

    /**
     * 批量文本向量化，返回顺序与入参一致
     */
    List<float[]> embedBatch(List<String> texts);
}
