package com.sky.service;

import com.sky.dto.ProductDTO;
import com.sky.dto.ProductPageQueryDTO;
import com.sky.dto.ProductSkuDTO;
import com.sky.result.PageResult;
import com.sky.vo.ProductVO;

import java.util.List;

public interface ProductService {

    /**
     * 新增商品（可同时保存 SKU），返回 spuId
     */
    Long save(ProductDTO productDTO);

    /**
     * 商品分页查询
     */
    PageResult pageQuery(ProductPageQueryDTO productPageQueryDTO);

    /**
     * 批量删除商品（仅允许下架商品）
     */
    void deleteBatch(List<Long> spuIds);

    /**
     * 管理端根据 spuId 查询商品详情（含全部 SKU）
     */
    ProductVO getById(Long spuId);

    /**
     * 修改商品基本信息，并 upsert 传入的 skus
     */
    void update(ProductDTO productDTO);

    /**
     * 管理端按分类查询上架商品
     */
    List<ProductVO> list(Long categoryId);

    /**
     * 商品上下架
     */
    void startOrStop(Integer status, Long spuId);

    /**
     * 新增 SKU
     */
    void addSku(ProductSkuDTO productSkuDTO);

    /**
     * 修改 SKU
     */
    void updateSku(ProductSkuDTO productSkuDTO);

    /**
     * 删除 SKU
     */
    void deleteSku(Long skuId);

    /**
     * SKU 上下架
     */
    void startOrStopSku(Integer status, Long skuId);

    /**
     * 用户端上架商品列表（仅上架 SKU）
     */
    List<ProductVO> listForUser(Long categoryId);

    /**
     * 用户端商品详情（仅上架 SKU）
     */
    ProductVO getDetailForUser(Long spuId);

    /**
     * 用户端/Agent 结构化关键词搜索（仅上架商品与 SKU）
     */
    List<ProductVO> searchOnSale(String keyword, Long categoryId);

    /**
     * 按上架 SKU 最低价刷新商品展示价
     */
    void refreshPrice(Long spuId);
}
