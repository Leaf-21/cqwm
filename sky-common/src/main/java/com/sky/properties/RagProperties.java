package com.sky.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * RAG 检索配置
 */
@Component
@ConfigurationProperties(prefix = "sky.rag")
@Data
public class RagProperties {

    private String internalToken = "mall-rag-internal";

    private int topK = 5;

    private int candidateMultiplier = 3;

    private int chunkSize = 400;

    private int chunkOverlap = 80;

    private double denseWeight = 0.6;

    private double sparseWeight = 0.4;

    private int rrfK = 60;

    private double minDenseScore = 0.20;

    private double minFusedScore = 0.30;

    private int maxQueryTerms = 8;

    private boolean bootstrapEnabled = true;

    private String ruleLocation = "classpath:knowledge/*.md";
}
