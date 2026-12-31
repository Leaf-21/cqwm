package com.sky.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 对话回答的来源标识
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatSourceVO implements Serializable {
    private static final long serialVersionUID = 1L;

    //product / rule / tool
    private String domain;

    //商品为 skuId；规则为 knowledge_document.id；工具为工具名
    private String sourceId;

    private String docTitle;

    private Integer chunkIndex;

    //工具来源时的工具名
    private String toolName;
}
