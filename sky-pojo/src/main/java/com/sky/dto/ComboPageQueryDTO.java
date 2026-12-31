package com.sky.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class ComboPageQueryDTO implements Serializable {

    private int page = 1;

    private int pageSize = 10;

    //组合套餐名称
    private String name;

    //分类id
    private Long categoryId;

    //0 下架 1 上架
    private Integer status;
}
