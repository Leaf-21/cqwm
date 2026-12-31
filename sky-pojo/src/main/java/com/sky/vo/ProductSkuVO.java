package com.sky.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductSkuVO implements Serializable {

    private Long skuId;

    private Long spuId;

    private String name;

    private String specJson;

    private BigDecimal price;

    private Integer stock;

    private String image;

    private Integer status;
}
