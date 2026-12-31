package com.sky.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 商家发货入参
 */
@Data
public class OrdersShipDTO implements Serializable {

    //物流公司（为空时默认“模拟快递”）
    private String shippingCompany;

    //物流单号（为空时服务端生成 MOCK + 时间戳）
    private String trackingNo;
}
