package com.sky.dto;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 商品 SKU 入参
 */
@Data
public class ProductSkuDTO implements Serializable {

    private Long skuId;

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
}
