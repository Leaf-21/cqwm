package com.sky.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class OrdersSubmitDTO implements Serializable {
    //收货地址id
    private Long addressBookId;
    //付款方式 1模拟微信支付 2模拟支付宝
    private Integer payMethod = 1;
    //备注
    private String remark;
    //预计送达时间
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime estimatedDeliveryTime;
    //发货方式 1立即发货 0预约发货
    private Integer shippingType;
    //运费（服务端按配置重算，忽略客户端传值）
    private BigDecimal shippingFee;
    //总金额（服务端按 SKU 实时价重算，忽略客户端传值）
    private BigDecimal amount;
}
