package com.sky.ai.tool;

import com.sky.entity.OrderDetail;
import com.sky.exception.OrderBusinessException;
import com.sky.service.OrderService;
import com.sky.vo.OrderVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderToolsTest {

    @Mock
    private OrderService orderService;

    @InjectMocks
    private OrderTools orderTools;

    private OrderVO order(int status, int payStatus) {
        OrderVO vo = new OrderVO();
        vo.setId(1L);
        vo.setNumber("20250101001");
        vo.setStatus(status);
        vo.setPayStatus(payStatus);
        vo.setAmount(new BigDecimal("129.00"));
        vo.setOrderTime(LocalDateTime.of(2025, 1, 1, 10, 0));
        vo.setConsignee("演示用户");
        vo.setPhone("13800000000");
        vo.setAddress("上海市浦东新区张江路 100 号");
        vo.setOrderDetailList(Collections.singletonList(OrderDetail.builder()
                .productName("敏感肌修护保湿面霜 50ml").productId(1L).skuId(1001L)
                .specJson("{\"规格\":\"50ml\"}").number(1).amount(new BigDecimal("129.00")).build()));
        return vo;
    }

    @Test
    @SuppressWarnings("unchecked")
    void queryOrder_returnsRealStatusAmountItemsAndLogistics() {
        when(orderService.detailsForUserRef("20250101001")).thenReturn(order(2, 1));

        Map<String, Object> result = orderTools.queryOrder("20250101001");

        assertThat(result.get("success")).isEqualTo(true);
        assertThat(result.get("orderNumber")).isEqualTo("20250101001");
        assertThat(result.get("status")).isEqualTo(2);
        assertThat(result.get("statusText")).isEqualTo("待发货");
        assertThat(result.get("payStatusText")).isEqualTo("已支付");
        assertThat(String.valueOf(result.get("logisticsNote"))).contains("等待商家发货");
        assertThat((java.util.List<Map<String, Object>>) result.get("items")).hasSize(1);
        Map<String, Object> item = ((java.util.List<Map<String, Object>>) result.get("items")).get(0);
        assertThat(item.get("productName")).isEqualTo("敏感肌修护保湿面霜 50ml");
        assertThat(item.get("skuId")).isEqualTo(1001L);
    }

    @Test
    void queryOrder_businessFailureReturnsSuccessFalse() {
        when(orderService.detailsForUserRef("999")).thenThrow(new OrderBusinessException("订单不存在"));
        Map<String, Object> result = orderTools.queryOrder("999");
        assertThat(result.get("success")).isEqualTo(false);
        assertThat(result.get("message")).isEqualTo("订单不存在");
    }

    @Test
    void cancelOrder_pendingShipmentPaid_cancelsAndRefunds() {
        when(orderService.detailsForUserRef("20250101002")).thenReturn(order(2, 1));
        OrderVO cancelled = order(5, 2);
        cancelled.setNumber("20250101002");
        when(orderService.detailsForUserRef("1")).thenReturn(cancelled);

        Map<String, Object> result = orderTools.cancelOrder("20250101002", "不想要了");

        verify(orderService).userCancelById(1L, "不想要了");
        assertThat(result.get("success")).isEqualTo(true);
        assertThat(result.get("statusText")).isEqualTo("已取消");
        assertThat(result.get("refunded")).isEqualTo(true);
        assertThat(String.valueOf(result.get("message"))).contains("原路退回");
    }

    @Test
    void cancelOrder_shippedOrder_returnsFailureWithoutCallingCancel() {
        when(orderService.detailsForUserRef("20250101001")).thenReturn(order(3, 1));

        Map<String, Object> result = orderTools.cancelOrder("20250101001", null);

        assertThat(result.get("success")).isEqualTo(false);
        assertThat(String.valueOf(result.get("message"))).contains("已发货").contains("仅待支付或待发货");
        verify(orderService, never()).userCancelById(1L, "用户取消");
    }

    @Test
    void cancelOrder_unpaidOrder_usesDefaultReasonAndNoRefund() {
        when(orderService.detailsForUserRef("20250101003")).thenReturn(order(1, 0));
        OrderVO cancelled = order(5, 0);
        cancelled.setNumber("20250101003");
        when(orderService.detailsForUserRef("1")).thenReturn(cancelled);

        Map<String, Object> result = orderTools.cancelOrder("20250101003", "  ");

        verify(orderService).userCancelById(1L, "用户取消");
        assertThat(result.get("success")).isEqualTo(true);
        assertThat(result.get("refunded")).isEqualTo(false);
        assertThat(result.get("message")).isEqualTo("订单已取消");
    }
}
