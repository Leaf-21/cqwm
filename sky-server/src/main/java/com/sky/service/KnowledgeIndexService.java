package com.sky.service;

import com.sky.result.PageResult;
import com.sky.vo.KnowledgeImportVO;

import java.util.List;

/**
 * 知识库索引服务：规则文档导入、商品 SKU 知识构建、向量化与索引维护
 */
public interface KnowledgeIndexService {

    /**
     * 导入 markdown/txt 规则文档并切分向量化
     */
    KnowledgeImportVO importRule(String title, String filename, String content);

    /**
     * 文档分页
     */
    PageResult page(String domain, String keyword, int page, int pageSize);

    /**
     * 删除文档及其片段/向量
     */
    void deleteDocument(Long id);

    /**
     * 全量重建：商品知识库 + 规则知识库向量
     */
    void rebuildAll();

    /**
     * 全量重建商品知识库（普通商品 + 组合套餐的 SKU）
     */
    void rebuildAllProducts();

    /**
     * 重建单个 SPU 下相关 SKU 的文档与向量（下架/删除的 SKU 会被移除）
     */
    void reindexProduct(Long spuId);

    /**
     * 删除若干 SKU 对应的商品知识文档与向量
     */
    void removeSkuDocs(List<Long> skuIds);

    /**
     * 统计某域文档数
     */
    int countByDomain(String domain);
}
