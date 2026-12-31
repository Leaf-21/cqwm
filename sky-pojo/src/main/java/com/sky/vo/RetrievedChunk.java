package com.sky.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 检索返回片段
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RetrievedChunk implements Serializable {
    private static final long serialVersionUID = 1L;

    private String content;

    //商品片段为 skuId；规则片段为 knowledge_document.id
    private String sourceId;

    //RRF 融合后归一化分数 0~1
    private Double score;

    //product / rule
    private String domain;

    private String docTitle;

    private Integer chunkIndex;
}
