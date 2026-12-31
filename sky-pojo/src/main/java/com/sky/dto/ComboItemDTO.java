package com.sky.dto;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 组合套餐明细入参
 */
@Data
public class ComboItemDTO implements Serializable {

    private Long comboSpuId;

    //组合内商品 SKU
    private Long skuId;

    //SKU 名称（为空时服务端按 SKU 填充）
    private String name;

    //SKU 单价（为空时服务端按 SKU 填充）
    private BigDecimal price;

    //份数
    private Integer copies = 1;
}
