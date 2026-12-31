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
public class ComboItemVO implements Serializable {

    private Long skuId;

    private String productName;

    private String specJson;

    private Integer copies;

    private String image;

    private String description;

    private BigDecimal price;
}
