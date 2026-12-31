package com.sky.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 订单明细（商品 SKU 快照）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderDetail implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;

    //订单id
    private Long orderId;

    //商品 SPU id
    private Long productId;

    //商品 SKU id
    private Long skuId;

    //商品名称快照
    private String productName;

    //规格 JSON 快照
    private String specJson;

    //图片快照
    private String image;

    //数量
    private Integer number;

    //小计金额（下单时 SKU 单价 × 数量）
    private BigDecimal amount;
}
