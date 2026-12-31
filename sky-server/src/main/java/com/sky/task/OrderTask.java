package com.sky.task;

import com.sky.service.OrderService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Date;

/**
 * 订单状态定时任务：支付超时自动取消并回补库存；已发货超时自动完成
 */
@Component
@Slf4j
public class OrderTask {

    @Autowired
    private OrderService orderService;

    @Scheduled(cron = "0 * * * * ?")
    public void processTimeoutOrder() {
        log.debug("处理支付超时订单：{}", new Date());
        try {
            orderService.cancelTimeoutOrders();
        } catch (Exception e) {
            log.error("处理支付超时订单失败：{}", e.getMessage());
        }
    }

    @Scheduled(cron = "0 0 1 * * ?")
    public void processShippedOrder() {
        log.debug("处理已发货超时自动完成订单：{}", new Date());
        try {
            orderService.autoCompleteShippedOrders();
        } catch (Exception e) {
            log.error("处理已发货订单失败：{}", e.getMessage());
        }
    }
}
