package com.sky.mapper;

import com.sky.entity.ProductSku;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.util.List;

@Mapper
public interface ProductSkuMapper {

    /**
     * 查询某 SPU 下的 SKU，status 为空时查询全部
     */
    List<ProductSku> listBySpuId(@Param("spuId") Long spuId, @Param("status") Integer status);

    /**
     * 根据 spuId 列表批量查询 SKU（用于分页结果补齐）
     */
    List<ProductSku> listBySpuIds(@Param("spuIds") List<Long> spuIds, @Param("status") Integer status);

    /**
     * 根据 skuId 查询
     */
    ProductSku getById(@Param("skuId") Long skuId);

    /**
     * 新增 SKU
     */
    void insert(ProductSku productSku);

    /**
     * 修改 SKU（非空字段更新）
     */
    void update(ProductSku productSku);

    /**
     * 删除单个 SKU
     */
    void deleteById(@Param("skuId") Long skuId);

    /**
     * 删除某 SPU 下全部 SKU
     */
    void deleteBySpuId(@Param("spuId") Long spuId);

    /**
     * 原子扣减库存：仅当 SKU 上架且库存充足时成功
     */
    int deductStock(@Param("skuId") Long skuId, @Param("number") Integer number);

    /**
     * 回补库存
     */
    int restoreStock(@Param("skuId") Long skuId, @Param("number") Integer number);

    /**
     * 查询某 SPU 上架 SKU 的最低价
     */
    BigDecimal minOnSalePrice(@Param("spuId") Long spuId);
}
