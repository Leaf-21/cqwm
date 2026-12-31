package com.sky.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 订单
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Orders implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;

    //订单号
    private String number;

    //订单状态 1待支付 2待发货 3已发货 4已完成 5已取消
    private Integer status;

    //下单用户id
    private Long userId;

    //收货地址id
    private Long addressBookId;

    //下单时间
    private LocalDateTime orderTime;

    //支付时间
    private LocalDateTime checkoutTime;

    //支付方式 1模拟微信支付 2模拟支付宝
    private Integer payMethod;

    //支付状态 0未支付 1已支付 2已退款
    private Integer payStatus;

    //实付金额（商品金额 + 运费）
    private BigDecimal amount;

    //订单备注
    private String remark;

    //下单用户名
    private String userName;

    //收货人手机号
    private String phone;

    //收货地址
    private String address;

    //收货人
    private String consignee;

    //取消原因
    private String cancelReason;

    //商家取消/拒单原因
    private String merchantCancelReason;

    //取消时间
    private LocalDateTime cancelTime;

    //预计送达时间
    private LocalDateTime estimatedDeliveryTime;

    //发货方式 1立即发货 0预约发货
    private Integer shippingType;

    //签收时间
    private LocalDateTime receiveTime;

    //运费
    private BigDecimal shippingFee;

    //物流公司
    private String shippingCompany;

    //物流单号
    private String trackingNo;

    //发货时间
    private LocalDateTime shippedTime;
}
