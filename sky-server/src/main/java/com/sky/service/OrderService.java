package com.sky.service;

import com.sky.dto.*;
import com.sky.result.PageResult;
import com.sky.vo.OrderPaymentVO;
import com.sky.vo.OrderStatisticsVO;
import com.sky.vo.OrderSubmitVO;
import com.sky.vo.OrderVO;

public interface OrderService {

    /**
     * 用户下单（按 SKU 实时价格计费 + 原子扣减库存）
     */
    OrderSubmitVO submitOrder(OrdersSubmitDTO ordersSubmitDTO);

    /**
     * 订单模拟支付
     */
    OrderPaymentVO payment(OrdersPaymentDTO ordersPaymentDTO);

    /**
     * 历史订单查询
     */
    PageResult pageQueryForUser(int pageNum, int pageSize, Integer status);

    /**
     * 用户查询自己的订单详情
     */
    OrderVO detailsForUser(Long id);

    /**
     * 按订单号或订单 id 查询当前用户订单（供智能客服工具使用）
     */
    OrderVO detailsForUserRef(String orderRef);

    /**
     * 管理端查询订单详情
     */
    OrderVO details(Long id);

    /**
     * 用户取消订单
     */
    void userCancelById(Long id);

    /**
     * 用户取消订单并指定原因
     */
    void userCancelById(Long id, String reason);

    /**
     * 再来一单（按订单明细的 skuId 回填购物车，跳过已下架 SKU）
     */
    String repetition(Long id);

    /**
     * 提醒发货
     */
    void remindShipment(Long id);

    /**
     * 管理端订单搜索
     */
    PageResult conditionSearch(OrdersPageQueryDTO ordersPageQueryDTO);

    /**
     * 各个状态的订单数量统计
     */
    OrderStatisticsVO statistics();

    /**
     * 商家发货
     */
    void ship(Long id, OrdersShipDTO ordersShipDTO);

    /**
     * 商家拒单/取消（待支付/待发货可操作，回补库存并模拟退款）
     */
    void reject(OrdersRejectionDTO ordersRejectionDTO);

    /**
     * 商家取消订单（待支付/待发货可操作，回补库存并模拟退款）
     */
    void cancel(OrdersCancelDTO ordersCancelDTO);

    /**
     * 确认完成/签收（已发货 -> 已完成）
     */
    void complete(Long id);

    /**
     * 定时任务：取消超过 15 分钟未支付订单并回补库存
     */
    void cancelTimeoutOrders();

    /**
     * 定时任务：已发货超过 60 分钟自动完成
     */
    void autoCompleteShippedOrders();
}
