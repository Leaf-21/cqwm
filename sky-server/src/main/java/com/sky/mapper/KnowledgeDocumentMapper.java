package com.sky.mapper;

import com.github.pagehelper.Page;
import com.sky.entity.KnowledgeDocument;
import com.sky.vo.KnowledgeDocumentVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface KnowledgeDocumentMapper {

    /**
     * 新增知识文档
     */
    void insert(KnowledgeDocument document);

    /**
     * 根据 id 查询（含内容）
     */
    KnowledgeDocument getById(@Param("id") Long id);

    /**
     * 管理端文档分页
     */
    Page<KnowledgeDocumentVO> pageQuery(@Param("domain") String domain, @Param("keyword") String keyword);

    /**
     * 按域查询全部文档（含内容，用于重建向量）
     */
    List<KnowledgeDocument> listByDomain(@Param("domain") String domain);

    /**
     * 查询指定来源文档 id 列表（用于商品/SKU 文档清理）
     */
    List<Long> listIdsBySourceIds(@Param("domain") String domain, @Param("sourceType") String sourceType,
                                  @Param("sourceIds") List<String> sourceIds);

    /**
     * 删除文档
     */
    void deleteById(@Param("id") Long id);

    /**
     * 批量删除文档
     */
    void deleteByIds(@Param("ids") List<Long> ids);

    /**
     * 统计某域文档数
     */
    Integer countByDomain(@Param("domain") String domain);
}
