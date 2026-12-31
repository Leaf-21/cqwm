package com.sky.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 组合套餐明细（组合套餐包含的商品 SKU）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ComboItem implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;

    //组合套餐 SPU
    private Long comboSpuId;

    //组合内商品 SKU
    private Long skuId;

    //SKU 名称快照
    private String name;

    //SKU 单价快照
    private BigDecimal price;

    //份数
    private Integer copies;
}
