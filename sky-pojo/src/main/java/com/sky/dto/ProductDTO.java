package com.sky.dto;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 商品 SPU 入参（复刻 DishDTO 结构，flavors 改为 skus）
 */
@Data
public class ProductDTO implements Serializable {

    private Long spuId;

    //商品名称
    private String name;

    //商品分类id
    private Long categoryId;

    //展示价/起售价
    private BigDecimal price;

    //图片
    private String image;

    //描述信息
    private String description;

    //卖点
    private String sellingPoint;

    //商品类型 1普通商品（管理端商品接口固定为 1）
    private Integer productType = 1;

    //0 下架 1 上架
    private Integer status;

    //SKU 列表
    private List<ProductSkuDTO> skus = new ArrayList<>();
}
