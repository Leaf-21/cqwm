package com.sky.vo;

import lombok.Data;

import java.io.Serializable;

@Data
public class OrderStatisticsVO implements Serializable {

    //待支付数量
    private Integer pendingPayment;

    //待发货数量
    private Integer pendingShipment;

    //已发货数量
    private Integer shipped;

    //已完成数量
    private Integer completed;
}
