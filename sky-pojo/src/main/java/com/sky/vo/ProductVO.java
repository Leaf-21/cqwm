package com.sky.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductVO implements Serializable {

    private Long spuId;

    private String name;

    private Long categoryId;

    private BigDecimal price;

    private String image;

    private String description;

    private String sellingPoint;

    private Integer productType;

    private Integer status;

    private LocalDateTime updateTime;

    private String categoryName;

    private List<ProductSkuVO> skus = new ArrayList<>();
}
