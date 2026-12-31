package com.sky.rag.vector;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 向量检索命中结果
 */
@Data
@AllArgsConstructor
public class VectorHit {

    private Long chunkId;

    private double score;
}
