package com.sky.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 商家拒单/取消订单请求
 */
@Data
public class OrdersRejectionDTO implements Serializable {

    private Long id;

    //商家取消/拒单原因
    private String merchantCancelReason;
}
