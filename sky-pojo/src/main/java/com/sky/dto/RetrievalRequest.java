package com.sky.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 内部检索请求
 */
@Data
public class RetrievalRequest implements Serializable {

    private String query;

    //为空时使用 sky.rag.top-k
    private Integer topK;

    //product / rule
    private String domain;
}
