package com.sky.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 加购请求：按 SKU 加购
 */
@Data
public class ShoppingCartDTO implements Serializable {

    private Long skuId;
}
