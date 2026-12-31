package com.sky.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 商品 SPU
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Product implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long spuId;

    //商品名称
    private String name;

    //商品分类id
    private Long categoryId;

    //展示价/起售价（由上架 SKU 最低价同步）
    private BigDecimal price;

    //图片
    private String image;

    //描述信息（作为 RAG 商品知识源）
    private String description;

    //卖点（作为 RAG 商品知识源）
    private String sellingPoint;

    //商品类型 1普通商品 2组合套餐
    private Integer productType;

    //0 下架 1 上架
    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    private Long createUser;

    private Long updateUser;
}
