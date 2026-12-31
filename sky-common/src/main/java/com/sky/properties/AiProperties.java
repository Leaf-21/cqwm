package com.sky.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * OpenAI 兼容 AI 接口配置（阿里云百炼 qwen3.8-flash / embedding）
 * 密钥通过环境变量 AI_API_KEY 注入，不写入配置文件与仓库
 */
@Component
@ConfigurationProperties(prefix = "sky.ai")
@Data
public class AiProperties {

    private String baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1";

    private String apiKey = "";

    private String chatModel = "qwen3.8-flash";

    private String embeddingModel = "qwen3.7-text-embedding-flash";

    private long chatTimeoutMs = 60000L;

    private long embeddingTimeoutMs = 15000L;

    private int embeddingBatchSize = 10;

    public boolean isRemoteEnabled() {
        return apiKey != null && !apiKey.trim().isEmpty();
    }
}
