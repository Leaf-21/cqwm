package com.sky.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 知识库文档
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class KnowledgeDocument implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;

    private String title;

    //product / rule
    private String domain;

    //rule_file / product_sku
    private String sourceType;

    //规则文档为 null；商品文档为 skuId
    private String sourceId;

    //原文/完整商品文档
    private String content;

    //1 启用 0 停用
    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
