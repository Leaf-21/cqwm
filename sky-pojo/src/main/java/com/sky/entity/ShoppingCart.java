package com.sky.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 购物车（按 SKU 存储）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShoppingCart implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;

    //商品展示名称
    private String name;

    //图片
    private String image;

    //用户id
    private Long userId;

    //商品 SPU id
    private Long spuId;

    //商品 SKU id
    private Long skuId;

    //规格 JSON 快照
    private String specJson;

    //数量
    private Integer number;

    //小计金额
    private BigDecimal amount;

    private LocalDateTime createTime;
}
