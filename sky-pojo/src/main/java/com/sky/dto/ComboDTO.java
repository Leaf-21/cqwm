package com.sky.dto;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 组合套餐入参（复刻 SetmealDTO 结构，setmealDishes 改为 items）
 */
@Data
public class ComboDTO implements Serializable {

    private Long spuId;

    //分类id（组合套餐分类）
    private Long categoryId;

    //组合套餐名称
    private String name;

    //组合套餐价格
    private BigDecimal price;

    //组合默认 SKU 库存
    private Integer stock;

    //默认 SKU id（编辑时回传）
    private Long skuId;

    //0 下架 1 上架
    private Integer status;

    //描述信息
    private String description;

    //图片
    private String image;

    //组合明细
    private List<ComboItemDTO> items = new ArrayList<>();
}
