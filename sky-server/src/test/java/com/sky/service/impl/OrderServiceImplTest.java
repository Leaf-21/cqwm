package com.sky.service.impl;

import com.sky.constant.OrderStatusConstant;
import com.sky.constant.PayStatusConstant;
import com.sky.context.BaseContext;
import com.sky.dto.OrdersCancelDTO;
import com.sky.dto.OrdersPaymentDTO;
import com.sky.dto.OrdersRejectionDTO;
import com.sky.dto.OrdersShipDTO;
import com.sky.dto.OrdersSubmitDTO;
import com.sky.entity.AddressBook;
import com.sky.entity.OrderDetail;
import com.sky.entity.Orders;
import com.sky.entity.Product;
import com.sky.entity.ProductSku;
import com.sky.entity.ShoppingCart;
import com.sky.entity.User;
import com.sky.exception.OrderBusinessException;
import com.sky.exception.StockNotEnoughException;
import com.sky.mapper.AddressBookMapper;
import com.sky.mapper.OrderDetailMapper;
import com.sky.mapper.OrderMapper;
import com.sky.mapper.ProductMapper;
import com.sky.mapper.ProductSkuMapper;
import com.sky.mapper.ShoppingCartMapper;
import com.sky.mapper.UserMapper;
import com.sky.vo.OrderPaymentVO;
import com.sky.vo.OrderSubmitVO;
import com.sky.websocket.WebSocketServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceImplTest {

    @Mock
    private OrderMapper orderMapper;
    @Mock
    private OrderDetailMapper orderDetailMapper;
    @Mock
    private ShoppingCartMapper shoppingCartMapper;
    @Mock
    private AddressBookMapper addressBookMapper;
    @Mock
    private UserMapper userMapper;
    @Mock
    private ProductSkuMapper productSkuMapper;
    @Mock
    private ProductMapper productMapper;
    @Mock
    private WebSocketServer webSocketServer;

    @InjectMocks
    private OrderServiceImpl orderService;

    @BeforeEach
    void setUp() {
        BaseContext.setCurrentId(1L);
    }

    @AfterEach
    void tearDown() {
        BaseContext.removeCurrentId();
    }

    private AddressBook address() {
        return AddressBook.builder().id(1L).userId(1L).consignee("演示用户").phone("13800000000")
                .provinceName("上海市").cityName("上海市").districtName("浦东新区").detail("张江路 100 号").build();
    }

    private ShoppingCart cart() {
        return ShoppingCart.builder().id(1L).userId(1L).spuId(1L).skuId(1001L).name("敏感肌修护保湿面霜 50ml")
                .specJson("{\"规格\":\"50ml\"}").number(2).amount(new BigDecimal("1.00")).build();
    }

    private ProductSku activeSku() {
        return ProductSku.builder().skuId(1001L).spuId(1L).name("敏感肌修护保湿面霜 50ml")
                .specJson("{\"规格\":\"50ml\"}").price(new BigDecimal("129.00")).stock(100).status(1).build();
    }

    private Product activeProduct() {
        return Product.builder().spuId(1L).name("敏感肌修护保湿面霜").status(1).productType(1).image("img").build();
    }

    @Test
    void submitOrder_recomputesAmountAndDeductsStockAtomically() {
        OrdersSubmitDTO dto = new OrdersSubmitDTO();
        dto.setAddressBookId(1L);
        dto.setPayMethod(1);
        dto.setAmount(new BigDecimal("0.01"));

        when(addressBookMapper.getById(1L)).thenReturn(address());
        when(shoppingCartMapper.list(any())).thenReturn(Collections.singletonList(cart()));
        when(productSkuMapper.getById(1001L)).thenReturn(activeSku());
        when(productMapper.getById(1L)).thenReturn(activeProduct());
        when(productSkuMapper.deductStock(1001L, 2)).thenReturn(1);
        when(userMapper.getById(1L)).thenReturn(User.builder().id(1L).name("demo").build());
        doAnswer(invocation -> {
            Orders order = invocation.getArgument(0);
            order.setId(100L);
            return null;
        }).when(orderMapper).insert(any(Orders.class));

        OrderSubmitVO result = orderService.submitOrder(dto);

        assertThat(result.getId()).isEqualTo(100L);
        assertThat(result.getOrderNumber()).isNotBlank();
        assertThat(result.getOrderAmount()).isEqualByComparingTo("258.00");

        ArgumentCaptor<Orders> orderCaptor = ArgumentCaptor.forClass(Orders.class);
        verify(orderMapper).insert(orderCaptor.capture());
        Orders saved = orderCaptor.getValue();
        assertThat(saved.getStatus()).isEqualTo(OrderStatusConstant.PENDING_PAYMENT);
        assertThat(saved.getPayStatus()).isEqualTo(PayStatusConstant.UN_PAID);
        assertThat(saved.getAmount()).isEqualByComparingTo("258.00");
        assertThat(saved.getAddress()).contains("上海市").contains("张江路 100 号");
        assertThat(saved.getShippingFee()).isEqualByComparingTo("0.00");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<OrderDetail>> detailCaptor = ArgumentCaptor.forClass(List.class);
        verify(orderDetailMapper).insertBatch(detailCaptor.capture());
        assertThat(detailCaptor.getValue()).hasSize(1);
        OrderDetail detail = detailCaptor.getValue().get(0);
        assertThat(detail.getOrderId()).isEqualTo(100L);
        assertThat(detail.getProductName()).isEqualTo("敏感肌修护保湿面霜 50ml");
        assertThat(detail.getProductId()).isEqualTo(1L);
        assertThat(detail.getSkuId()).isEqualTo(1001L);
        assertThat(detail.getSpecJson()).isEqualTo("{\"规格\":\"50ml\"}");
        assertThat(detail.getAmount()).isEqualByComparingTo("258.00");

        verify(productSkuMapper).deductStock(1001L, 2);
        verify(shoppingCartMapper).deleteByUserId(1L);
        verify(webSocketServer).sendToAllClient(anyString());
    }

    @Test
    void submitOrder_insufficientStock_throwsAndDoesNotCreateOrder() {
        OrdersSubmitDTO dto = new OrdersSubmitDTO();
        dto.setAddressBookId(1L);
        when(addressBookMapper.getById(1L)).thenReturn(address());
        when(shoppingCartMapper.list(any())).thenReturn(Collections.singletonList(cart()));
        when(productSkuMapper.getById(1001L)).thenReturn(activeSku());
        when(productMapper.getById(1L)).thenReturn(activeProduct());
        when(productSkuMapper.deductStock(1001L, 2)).thenReturn(0);

        assertThatThrownBy(() -> orderService.submitOrder(dto))
                .isInstanceOf(StockNotEnoughException.class)
                .hasMessageContaining("库存不足");
        verify(orderMapper, never()).insert(any());
        verify(orderDetailMapper, never()).insertBatch(anyList());
        verify(shoppingCartMapper, never()).deleteByUserId(anyLong());
    }

    @Test
    void submitOrder_addressBelongsToAnotherUser_throws() {
        AddressBook other = address();
        other.setUserId(2L);
        when(addressBookMapper.getById(1L)).thenReturn(other);
        OrdersSubmitDTO dto = new OrdersSubmitDTO();
        dto.setAddressBookId(1L);

        assertThatThrownBy(() -> orderService.submitOrder(dto))
                .isInstanceOf(com.sky.exception.AddressBookBusinessException.class)
                .hasMessageContaining("不属于当前用户");
    }

    @Test
    void payment_mockSuccess_movesToPendingShipment() {
        OrdersPaymentDTO dto = new OrdersPaymentDTO();
        dto.setOrderNumber("20250101001");
        dto.setPayMethod(1);
        Orders order = Orders.builder().id(100L).number("20250101001").userId(1L)
                .status(OrderStatusConstant.PENDING_PAYMENT).payStatus(PayStatusConstant.UN_PAID).build();
        when(orderMapper.getByNumberAndUserId("20250101001", 1L)).thenReturn(order);

        OrderPaymentVO result = orderService.payment(dto);

        assertThat(result.getPayStatus()).isEqualTo(PayStatusConstant.PAID);
        assertThat(result.getTradeNo()).isEqualTo("MOCKPAY20250101001");
        assertThat(result.getPayTime()).isNotNull();
        ArgumentCaptor<Orders> captor = ArgumentCaptor.forClass(Orders.class);
        verify(orderMapper).update(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(OrderStatusConstant.PENDING_SHIPMENT);
        assertThat(captor.getValue().getPayStatus()).isEqualTo(PayStatusConstant.PAID);
        assertThat(captor.getValue().getPayMethod()).isEqualTo(1);
        assertThat(captor.getValue().getCheckoutTime()).isNotNull();
    }

    @Test
    void payment_alreadyPaid_throws() {
        OrdersPaymentDTO dto = new OrdersPaymentDTO();
        dto.setOrderNumber("N1");
        when(orderMapper.getByNumberAndUserId("N1", 1L)).thenReturn(
                Orders.builder().id(100L).status(OrderStatusConstant.PENDING_SHIPMENT).build());

        assertThatThrownBy(() -> orderService.payment(dto))
                .isInstanceOf(OrderBusinessException.class)
                .hasMessageContaining("状态错误");
        verify(orderMapper, never()).update(any());
    }

    @Test
    void userCancelById_paidPendingShipment_restoresStockAndMarksRefunded() {
        Orders order = Orders.builder().id(100L).number("N1").userId(1L)
                .status(OrderStatusConstant.PENDING_SHIPMENT).payStatus(PayStatusConstant.PAID).build();
        when(orderMapper.getById(100L)).thenReturn(order);
        when(orderDetailMapper.getByOrderId(100L)).thenReturn(Collections.singletonList(
                OrderDetail.builder().orderId(100L).skuId(1001L).number(2).build()));

        orderService.userCancelById(100L);

        verify(productSkuMapper).restoreStock(1001L, 2);
        ArgumentCaptor<Orders> captor = ArgumentCaptor.forClass(Orders.class);
        verify(orderMapper).update(captor.capture());
        Orders update = captor.getValue();
        assertThat(update.getStatus()).isEqualTo(OrderStatusConstant.CANCELLED);
        assertThat(update.getPayStatus()).isEqualTo(PayStatusConstant.REFUNDED);
        assertThat(update.getCancelReason()).isEqualTo("用户取消");
        assertThat(update.getCancelTime()).isNotNull();
    }

    @Test
    void userCancelById_shippedOrder_throws() {
        when(orderMapper.getById(100L)).thenReturn(Orders.builder().id(100L).userId(1L)
                .status(OrderStatusConstant.SHIPPED).payStatus(PayStatusConstant.PAID).build());

        assertThatThrownBy(() -> orderService.userCancelById(100L))
                .isInstanceOf(OrderBusinessException.class)
                .hasMessageContaining("不允许取消");
        verify(productSkuMapper, never()).restoreStock(anyLong(), anyInt());
        verify(orderMapper, never()).update(any());
    }

    @Test
    void userCancelById_otherUsersOrder_throws() {
        when(orderMapper.getById(100L)).thenReturn(Orders.builder().id(100L).userId(2L)
                .status(OrderStatusConstant.PENDING_PAYMENT).build());

        assertThatThrownBy(() -> orderService.userCancelById(100L))
                .isInstanceOf(OrderBusinessException.class)
                .hasMessageContaining("无权");
        verify(productSkuMapper, never()).restoreStock(anyLong(), anyInt());
    }

    @Test
    void reject_paidOrder_restoresStockRefundsAndSetsMerchantReason() {
        OrdersRejectionDTO dto = new OrdersRejectionDTO();
        dto.setId(100L);
        dto.setMerchantCancelReason("仓库缺货");
        when(orderMapper.getById(100L)).thenReturn(Orders.builder().id(100L).number("N1").userId(1L)
                .status(OrderStatusConstant.PENDING_SHIPMENT).payStatus(PayStatusConstant.PAID).build());
        when(orderDetailMapper.getByOrderId(100L)).thenReturn(Collections.singletonList(
                OrderDetail.builder().orderId(100L).skuId(1001L).number(2).build()));

        orderService.reject(dto);

        verify(productSkuMapper).restoreStock(1001L, 2);
        ArgumentCaptor<Orders> captor = ArgumentCaptor.forClass(Orders.class);
        verify(orderMapper).update(captor.capture());
        Orders update = captor.getValue();
        assertThat(update.getStatus()).isEqualTo(OrderStatusConstant.CANCELLED);
        assertThat(update.getPayStatus()).isEqualTo(PayStatusConstant.REFUNDED);
        assertThat(update.getMerchantCancelReason()).isEqualTo("仓库缺货");
        assertThat(update.getCancelReason()).isNull();
    }

    @Test
    void cancel_adminCancel_setsCancelReasonAndRefundsIfPaid() {
        OrdersCancelDTO dto = new OrdersCancelDTO();
        dto.setId(100L);
        dto.setCancelReason("协商取消");
        when(orderMapper.getById(100L)).thenReturn(Orders.builder().id(100L).number("N1").userId(1L)
                .status(OrderStatusConstant.PENDING_SHIPMENT).payStatus(PayStatusConstant.PAID).build());
        when(orderDetailMapper.getByOrderId(100L)).thenReturn(Collections.singletonList(
                OrderDetail.builder().orderId(100L).skuId(1001L).number(1).build()));

        orderService.cancel(dto);

        verify(productSkuMapper).restoreStock(1001L, 1);
        ArgumentCaptor<Orders> captor = ArgumentCaptor.forClass(Orders.class);
        verify(orderMapper).update(captor.capture());
        assertThat(captor.getValue().getCancelReason()).isEqualTo("协商取消");
        assertThat(captor.getValue().getPayStatus()).isEqualTo(PayStatusConstant.REFUNDED);
    }

    @Test
    void ship_pendingShipment_writesLogisticsAndStatus() {
        when(orderMapper.getById(100L)).thenReturn(Orders.builder().id(100L)
                .status(OrderStatusConstant.PENDING_SHIPMENT).build());
        OrdersShipDTO dto = new OrdersShipDTO();
        dto.setShippingCompany("顺丰速运");
        dto.setTrackingNo("SF001");

        orderService.ship(100L, dto);

        ArgumentCaptor<Orders> captor = ArgumentCaptor.forClass(Orders.class);
        verify(orderMapper).update(captor.capture());
        Orders update = captor.getValue();
        assertThat(update.getStatus()).isEqualTo(OrderStatusConstant.SHIPPED);
        assertThat(update.getShippingCompany()).isEqualTo("顺丰速运");
        assertThat(update.getTrackingNo()).isEqualTo("SF001");
        assertThat(update.getShippedTime()).isNotNull();
    }

    @Test
    void ship_defaultLogisticsWhenBodyMissing() {
        when(orderMapper.getById(100L)).thenReturn(Orders.builder().id(100L)
                .status(OrderStatusConstant.PENDING_SHIPMENT).build());

        orderService.ship(100L, null);

        ArgumentCaptor<Orders> captor = ArgumentCaptor.forClass(Orders.class);
        verify(orderMapper).update(captor.capture());
        assertThat(captor.getValue().getShippingCompany()).isEqualTo("模拟快递");
        assertThat(captor.getValue().getTrackingNo()).startsWith("MOCK");
    }

    @Test
    void ship_unpaidOrder_throws() {
        when(orderMapper.getById(100L)).thenReturn(Orders.builder().id(100L)
                .status(OrderStatusConstant.PENDING_PAYMENT).build());

        assertThatThrownBy(() -> orderService.ship(100L, null))
                .isInstanceOf(OrderBusinessException.class)
                .hasMessageContaining("不允许发货");
    }

    @Test
    void complete_shippedOrder_setsReceiveTime() {
        when(orderMapper.getById(100L)).thenReturn(Orders.builder().id(100L)
                .status(OrderStatusConstant.SHIPPED).build());

        orderService.complete(100L);

        ArgumentCaptor<Orders> captor = ArgumentCaptor.forClass(Orders.class);
        verify(orderMapper).update(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(OrderStatusConstant.COMPLETED);
        assertThat(captor.getValue().getReceiveTime()).isNotNull();
    }

    @Test
    void complete_pendingShipment_throws() {
        when(orderMapper.getById(100L)).thenReturn(Orders.builder().id(100L)
                .status(OrderStatusConstant.PENDING_SHIPMENT).build());

        assertThatThrownBy(() -> orderService.complete(100L))
                .isInstanceOf(OrderBusinessException.class)
                .hasMessageContaining("不允许完成");
    }

    @Test
    void repetition_skipsOffShelfSkuAndAddsActiveSku() {
        when(orderMapper.getById(100L)).thenReturn(Orders.builder().id(100L).userId(1L).build());
        when(orderDetailMapper.getByOrderId(100L)).thenReturn(Arrays.asList(
                OrderDetail.builder().orderId(100L).skuId(1001L).productName("面霜 50ml").number(1).build(),
                OrderDetail.builder().orderId(100L).skuId(1002L).productName("面膜 10片").number(2).build()));
        when(productSkuMapper.getById(1001L)).thenReturn(activeSku());
        when(productMapper.getById(1L)).thenReturn(activeProduct());
        ProductSku offShelf = activeSku();
        offShelf.setSkuId(1002L);
        offShelf.setStatus(0);
        when(productSkuMapper.getById(1002L)).thenReturn(offShelf);
        when(shoppingCartMapper.list(any())).thenReturn(Collections.emptyList());

        String message = orderService.repetition(100L);

        assertThat(message).contains("部分商品已下架").contains("面膜 10片");
        ArgumentCaptor<ShoppingCart> captor = ArgumentCaptor.forClass(ShoppingCart.class);
        verify(shoppingCartMapper).insert(captor.capture());
        assertThat(captor.getValue().getSkuId()).isEqualTo(1001L);
        assertThat(captor.getValue().getNumber()).isEqualTo(1);
    }

    @Test
    void cancelTimeoutOrders_restoresStockAndCancels() {
        Orders unpaid = Orders.builder().id(200L).number("TIMEOUT1").userId(1L)
                .status(OrderStatusConstant.PENDING_PAYMENT).payStatus(PayStatusConstant.UN_PAID).build();
        when(orderMapper.getByStatusAndOrderTime(eq(OrderStatusConstant.PENDING_PAYMENT), any(LocalDateTime.class)))
                .thenReturn(Collections.singletonList(unpaid));
        when(orderDetailMapper.getByOrderId(200L)).thenReturn(Collections.singletonList(
                OrderDetail.builder().orderId(200L).skuId(1001L).number(3).build()));

        orderService.cancelTimeoutOrders();

        verify(productSkuMapper).restoreStock(1001L, 3);
        ArgumentCaptor<Orders> captor = ArgumentCaptor.forClass(Orders.class);
        verify(orderMapper).update(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(OrderStatusConstant.CANCELLED);
        assertThat(captor.getValue().getCancelReason()).isEqualTo("支付超时，自动取消");
        assertThat(captor.getValue().getPayStatus()).isNull();
    }

    @Test
    void detailsForUserRef_byOrderNumber_returnsOwnedOrder() {
        Orders order = Orders.builder().id(100L).number("20250101001").userId(1L)
                .status(OrderStatusConstant.PENDING_SHIPMENT).build();
        when(orderMapper.getByNumber("20250101001")).thenReturn(order);
        when(orderDetailMapper.getByOrderId(100L)).thenReturn(Collections.singletonList(
                OrderDetail.builder().orderId(100L).productName("面霜 50ml").skuId(1001L).number(1).build()));

        com.sky.vo.OrderVO vo = orderService.detailsForUserRef("20250101001");

        assertThat(vo.getNumber()).isEqualTo("20250101001");
        assertThat(vo.getOrderDetailList()).hasSize(1);
        assertThat(vo.getOrderItems()).contains("面霜 50ml");
    }

    @Test
    void detailsForUserRef_numericIdFallback() {
        when(orderMapper.getByNumber("1")).thenReturn(null);
        when(orderMapper.getById(1L)).thenReturn(Orders.builder().id(1L).number("N1").userId(1L).build());
        when(orderDetailMapper.getByOrderId(1L)).thenReturn(Collections.emptyList());

        com.sky.vo.OrderVO vo = orderService.detailsForUserRef("1");

        assertThat(vo.getId()).isEqualTo(1L);
    }

    @Test
    void detailsForUserRef_otherUsersOrder_throws() {
        when(orderMapper.getByNumber("20250101001")).thenReturn(
                Orders.builder().id(100L).number("20250101001").userId(2L).build());

        assertThatThrownBy(() -> orderService.detailsForUserRef("20250101001"))
                .isInstanceOf(OrderBusinessException.class)
                .hasMessageContaining("无权");
    }

    @Test
    void detailsForUserRef_notFound_throws() {
        when(orderMapper.getByNumber("999")).thenReturn(null);
        when(orderMapper.getById(999L)).thenReturn(null);

        assertThatThrownBy(() -> orderService.detailsForUserRef("999"))
                .isInstanceOf(OrderBusinessException.class)
                .hasMessageContaining("订单不存在");
    }
}
