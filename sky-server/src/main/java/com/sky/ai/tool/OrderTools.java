package com.sky.ai.tool;

import com.sky.constant.OrderStatusConstant;
import com.sky.constant.PayStatusConstant;
import com.sky.entity.OrderDetail;
import com.sky.exception.BaseException;
import com.sky.service.OrderService;
import com.sky.vo.OrderVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 订单类 Function Calling 工具（真实业务接口，工具内部通过 BaseContext 获取当前用户）
 */
@Component
@Slf4j
public class OrderTools {

    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private OrderService orderService;

    @AiTool(name = "queryOrder",
            description = "只读查询当前登录用户的订单状态、实付金额、商品明细与物流信息。用户询问订单状态、订单详情、物流或发货进度时必须调用本工具；"
                    + "orderId 可传订单号（如 20250101001）或订单主键 ID。在拿到工具返回之前不得猜测或断言订单状态。")
    public Map<String, Object> queryOrder(
            @AiToolParam(name = "orderId", description = "订单号（如 20250101001）或订单主键 ID") String orderId) {
        try {
            OrderVO order = orderService.detailsForUserRef(orderId);
            Map<String, Object> result = buildOrderResult(order);
            log.info("queryOrder 工具执行成功：orderId={}, orderNumber={}", orderId, order.getNumber());
            return result;
        } catch (BaseException e) {
            log.info("queryOrder 工具返回失败：orderId={}, msg={}", orderId, e.getMessage());
            return fail(orderId, e.getMessage());
        }
    }

    @AiTool(name = "cancelOrder",
            description = "取消当前登录用户的订单（写操作）。仅当用户明确要求取消订单（例如“取消订单 20250101002”“帮我取消订单”）时才可调用；"
                    + "仅待支付(1)或待发货(2)状态允许取消，已支付订单会模拟退款并回补库存。reason 填写用户说明的取消原因，用户未说明时留空。")
    public Map<String, Object> cancelOrder(
            @AiToolParam(name = "orderId", description = "要取消的订单号（如 20250101002）或订单主键 ID") String orderId,
            @AiToolParam(name = "reason", description = "用户说明的取消原因，可为空", required = false) String reason) {
        try {
            OrderVO before = orderService.detailsForUserRef(orderId);
            if (!OrderStatusConstant.PENDING_PAYMENT.equals(before.getStatus())
                    && !OrderStatusConstant.PENDING_SHIPMENT.equals(before.getStatus())) {
                return fail(orderId, "当前订单状态为「" + statusText(before.getStatus()) + "」，仅待支付或待发货订单可以取消");
            }
            boolean refunded = PayStatusConstant.PAID.equals(before.getPayStatus());
            String cancelReason = StringUtils.hasText(reason) ? reason.trim() : "用户取消";
            orderService.userCancelById(before.getId(), cancelReason);
            OrderVO after = orderService.detailsForUserRef(String.valueOf(before.getId()));
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("success", true);
            result.put("orderId", after.getId());
            result.put("orderNumber", after.getNumber());
            result.put("status", after.getStatus());
            result.put("statusText", statusText(after.getStatus()));
            result.put("refunded", refunded);
            result.put("message", refunded ? "订单已取消，已支付金额将原路退回" : "订单已取消");
            log.info("cancelOrder 工具执行成功：orderNumber={}, refunded={}", after.getNumber(), refunded);
            return result;
        } catch (BaseException e) {
            log.info("cancelOrder 工具返回失败：orderId={}, msg={}", orderId, e.getMessage());
            return fail(orderId, e.getMessage());
        }
    }

    private Map<String, Object> buildOrderResult(OrderVO order) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", true);
        result.put("orderId", order.getId());
        result.put("orderNumber", order.getNumber());
        result.put("status", order.getStatus());
        result.put("statusText", statusText(order.getStatus()));
        result.put("payStatus", order.getPayStatus());
        result.put("payStatusText", payStatusText(order.getPayStatus()));
        result.put("amount", order.getAmount());
        result.put("orderTime", format(order.getOrderTime()));
        result.put("checkoutTime", format(order.getCheckoutTime()));
        result.put("consignee", order.getConsignee());
        result.put("phone", order.getPhone());
        result.put("address", order.getAddress());
        result.put("remark", order.getRemark());

        List<Map<String, Object>> items = new ArrayList<>();
        if (!CollectionUtils.isEmpty(order.getOrderDetailList())) {
            for (OrderDetail detail : order.getOrderDetailList()) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("productName", detail.getProductName());
                item.put("productId", detail.getProductId());
                item.put("skuId", detail.getSkuId());
                item.put("specJson", detail.getSpecJson());
                item.put("quantity", detail.getNumber());
                item.put("amount", detail.getAmount());
                items.add(item);
            }
        }
        result.put("items", items);

        Map<String, Object> logistics = new LinkedHashMap<>();
        logistics.put("shippingCompany", order.getShippingCompany());
        logistics.put("trackingNo", order.getTrackingNo());
        logistics.put("shippedTime", format(order.getShippedTime()));
        logistics.put("receiveTime", format(order.getReceiveTime()));
        result.put("logistics", logistics);
        result.put("logisticsNote", logisticsNote(order));
        return result;
    }

    private String logisticsNote(OrderVO order) {
        Integer status = order.getStatus();
        if (OrderStatusConstant.PENDING_PAYMENT.equals(status)) {
            return "订单尚未支付，暂无物流信息";
        }
        if (OrderStatusConstant.PENDING_SHIPMENT.equals(status)) {
            return "订单已支付，等待商家发货，暂无物流单号";
        }
        if (OrderStatusConstant.SHIPPED.equals(status) || OrderStatusConstant.COMPLETED.equals(status)) {
            String company = StringUtils.hasText(order.getShippingCompany()) ? order.getShippingCompany() : "模拟快递";
            String trackingNo = StringUtils.hasText(order.getTrackingNo()) ? order.getTrackingNo() : "暂无";
            String note = "物流公司：" + company + "，运单号：" + trackingNo;
            if (order.getShippedTime() != null) {
                note += "，发货时间：" + format(order.getShippedTime());
            }
            if (order.getReceiveTime() != null) {
                note += "，签收时间：" + format(order.getReceiveTime());
            }
            return note;
        }
        if (OrderStatusConstant.CANCELLED.equals(status)) {
            String reason = StringUtils.hasText(order.getCancelReason()) ? order.getCancelReason() : order.getMerchantCancelReason();
            return "订单已取消" + (StringUtils.hasText(reason) ? "，原因：" + reason : "");
        }
        return "暂无物流信息";
    }

    private Map<String, Object> fail(String orderId, String message) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", false);
        result.put("orderId", orderId);
        result.put("message", message);
        return result;
    }

    private String statusText(Integer status) {
        if (OrderStatusConstant.PENDING_PAYMENT.equals(status)) {
            return "待支付";
        }
        if (OrderStatusConstant.PENDING_SHIPMENT.equals(status)) {
            return "待发货";
        }
        if (OrderStatusConstant.SHIPPED.equals(status)) {
            return "已发货";
        }
        if (OrderStatusConstant.COMPLETED.equals(status)) {
            return "已完成";
        }
        if (OrderStatusConstant.CANCELLED.equals(status)) {
            return "已取消";
        }
        return "未知状态";
    }

    private String payStatusText(Integer payStatus) {
        if (PayStatusConstant.UN_PAID.equals(payStatus)) {
            return "未支付";
        }
        if (PayStatusConstant.PAID.equals(payStatus)) {
            return "已支付";
        }
        if (PayStatusConstant.REFUNDED.equals(payStatus)) {
            return "已退款";
        }
        return "未知";
    }

    private String format(LocalDateTime time) {
        return time == null ? null : TIME_FORMATTER.format(time);
    }
}
