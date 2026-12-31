package com.sky.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 商品 SKU 规格
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductSku implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long skuId;

    //所属 SPU
    private Long spuId;

    //SKU 展示名
    private String name;

    //规格 JSON，例如 {"规格":"50ml"}
    private String specJson;

    //SKU 价格
    private BigDecimal price;

    //库存
    private Integer stock;

    //SKU 图片
    private String image;

    //0 下架 1 上架
    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
