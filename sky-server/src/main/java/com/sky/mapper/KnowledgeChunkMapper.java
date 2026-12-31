package com.sky.mapper;

import com.sky.entity.KnowledgeChunk;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface KnowledgeChunkMapper {

    /**
     * 批量插入知识片段（含向量）
     */
    void insertBatch(@Param("chunks") List<KnowledgeChunk> chunks);

    /**
     * 查询某文档的全部片段
     */
    List<KnowledgeChunk> listByDocumentId(@Param("documentId") Long documentId);

    /**
     * 查询启用文档的全部有效向量（用于加载内存向量索引）
     */
    List<KnowledgeChunk> listWithEmbedding();

    /**
     * 查询某域启用文档的全部文本片段（不含 embedding，用于 BM25 统计与结果拼装）
     */
    List<KnowledgeChunk> listTextByDomain(@Param("domain") String domain);

    /**
     * MySQL LIKE 关键词候选召回：返回包含任一词项的片段 id
     */
    List<Long> searchIdsByKeywords(@Param("domain") String domain, @Param("terms") List<String> terms);

    /**
     * 删除某文档的片段
     */
    void deleteByDocumentId(@Param("documentId") Long documentId);

    /**
     * 批量删除文档的片段
     */
    void deleteByDocumentIds(@Param("documentIds") List<Long> documentIds);

    /**
     * 统计某域片段数
     */
    Integer countByDomain(@Param("domain") String domain);
}
