package com.sky.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 模拟支付结果
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderPaymentVO implements Serializable {

    //订单号
    private String orderNumber;

    //支付状态 1已支付
    private Integer payStatus;

    //支付方式 1模拟微信支付 2模拟支付宝
    private Integer payMethod;

    //支付时间
    private LocalDateTime payTime;

    //模拟交易流水号
    private String tradeNo;
}
