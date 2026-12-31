package com.sky.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 知识片段 + 向量（embedding 为 float32 小端序 BLOB）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class KnowledgeChunk implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;

    private Long documentId;

    private String domain;

    //商品为 skuId；规则为 knowledge_document.id
    private String sourceId;

    private String docTitle;

    private Integer chunkIndex;

    private String content;

    private Integer tokenCount;

    //float32 小端序向量
    private byte[] embedding;

    private String embeddingModel;

    private Integer embeddingDim;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
