package com.sky.service.impl;

import com.alibaba.fastjson.JSON;
import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import com.sky.constant.MallMessageConstant;
import com.sky.constant.MessageConstant;
import com.sky.constant.OrderStatusConstant;
import com.sky.constant.PayStatusConstant;
import com.sky.constant.ProductStatusConstant;
import com.sky.context.BaseContext;
import com.sky.dto.*;
import com.sky.entity.AddressBook;
import com.sky.entity.OrderDetail;
import com.sky.entity.Orders;
import com.sky.entity.Product;
import com.sky.entity.ProductSku;
import com.sky.entity.ShoppingCart;
import com.sky.entity.User;
import com.sky.exception.AddressBookBusinessException;
import com.sky.exception.OrderBusinessException;
import com.sky.exception.ProductBusinessException;
import com.sky.exception.ShoppingCartBusinessException;
import com.sky.exception.StockNotEnoughException;
import com.sky.exception.UserNotLoginException;
import com.sky.mapper.AddressBookMapper;
import com.sky.mapper.OrderDetailMapper;
import com.sky.mapper.OrderMapper;
import com.sky.mapper.ProductMapper;
import com.sky.mapper.ProductSkuMapper;
import com.sky.mapper.ShoppingCartMapper;
import com.sky.mapper.UserMapper;
import com.sky.result.PageResult;
import com.sky.service.OrderService;
import com.sky.vo.OrderPaymentVO;
import com.sky.vo.OrderStatisticsVO;
import com.sky.vo.OrderSubmitVO;
import com.sky.vo.OrderVO;
import com.sky.websocket.WebSocketServer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

@Service
@Slf4j
public class OrderServiceImpl implements OrderService {

    private static final DateTimeFormatter ORDER_NUMBER_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    @Autowired
    private OrderMapper orderMapper;

    @Autowired
    private OrderDetailMapper orderDetailMapper;

    @Autowired
    private ShoppingCartMapper shoppingCartMapper;

    @Autowired
    private AddressBookMapper addressBookMapper;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private ProductSkuMapper productSkuMapper;

    @Autowired
    private ProductMapper productMapper;

    @Autowired
    private WebSocketServer webSocketServer;

    @Value("${sky.shop.shipping-fee:0.00}")
    private BigDecimal shippingFee = BigDecimal.ZERO;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public OrderSubmitVO submitOrder(OrdersSubmitDTO ordersSubmitDTO) {
        Long userId = requireUserId();
        if (ordersSubmitDTO == null || ordersSubmitDTO.getAddressBookId() == null) {
            throw new AddressBookBusinessException(MessageConstant.ADDRESS_BOOK_IS_NULL);
        }
        AddressBook addressBook = addressBookMapper.getById(ordersSubmitDTO.getAddressBookId());
        if (addressBook == null) {
            throw new AddressBookBusinessException(MessageConstant.ADDRESS_BOOK_IS_NULL);
        }
        if (!userId.equals(addressBook.getUserId())) {
            throw new AddressBookBusinessException(MallMessageConstant.ADDRESS_NOT_BELONG_TO_USER);
        }

        ShoppingCart query = ShoppingCart.builder().userId(userId).build();
        List<ShoppingCart> cartList = shoppingCartMapper.list(query);
        if (CollectionUtils.isEmpty(cartList)) {
            throw new ShoppingCartBusinessException(MessageConstant.SHOPPING_CART_IS_NULL);
        }

        LocalDateTime now = LocalDateTime.now();
        BigDecimal goodsAmount = BigDecimal.ZERO;
        List<OrderDetail> orderDetailList = new ArrayList<>();
        for (ShoppingCart cart : cartList) {
            if (cart.getSkuId() == null || cart.getNumber() == null || cart.getNumber() <= 0) {
                throw new ShoppingCartBusinessException(MallMessageConstant.CART_SKU_REQUIRED);
            }
            ProductSku sku = productSkuMapper.getById(cart.getSkuId());
            if (sku == null || !ProductStatusConstant.ON_SALE.equals(sku.getStatus())) {
                throw new ProductBusinessException(MallMessageConstant.PRODUCT_SKU_NOT_ON_SALE);
            }
            Product product = productMapper.getById(sku.getSpuId());
            if (product == null || !ProductStatusConstant.ON_SALE.equals(product.getStatus())) {
                throw new ProductBusinessException(MallMessageConstant.PRODUCT_NOT_ON_SALE);
            }

            int affected = productSkuMapper.deductStock(sku.getSkuId(), cart.getNumber());
            if (affected != 1) {
                throw new StockNotEnoughException(MallMessageConstant.STOCK_NOT_ENOUGH + buildProductName(product, sku));
            }

            BigDecimal lineAmount = sku.getPrice().multiply(BigDecimal.valueOf(cart.getNumber()));
            goodsAmount = goodsAmount.add(lineAmount);
            orderDetailList.add(OrderDetail.builder()
                    .productId(product.getSpuId())
                    .skuId(sku.getSkuId())
                    .productName(buildProductName(product, sku))
                    .specJson(sku.getSpecJson())
                    .image(StringUtils.hasText(sku.getImage()) ? sku.getImage() : product.getImage())
                    .number(cart.getNumber())
                    .amount(lineAmount)
                    .build());
        }

        BigDecimal fee = shippingFee == null ? BigDecimal.ZERO : shippingFee;
        if (fee.compareTo(BigDecimal.ZERO) < 0) {
            fee = BigDecimal.ZERO;
        }
        BigDecimal totalAmount = goodsAmount.add(fee);

        User user = userMapper.getById(userId);
        Orders order = Orders.builder()
                .number(generateOrderNumber(now))
                .status(OrderStatusConstant.PENDING_PAYMENT)
                .userId(userId)
                .addressBookId(addressBook.getId())
                .orderTime(now)
                .payMethod(ordersSubmitDTO.getPayMethod() == null ? 1 : ordersSubmitDTO.getPayMethod())
                .payStatus(PayStatusConstant.UN_PAID)
                .amount(totalAmount)
                .remark(ordersSubmitDTO.getRemark())
                .userName(user != null && StringUtils.hasText(user.getName()) ? user.getName() : addressBook.getConsignee())
                .phone(addressBook.getPhone())
                .address(fullAddress(addressBook))
                .consignee(addressBook.getConsignee())
                .estimatedDeliveryTime(ordersSubmitDTO.getEstimatedDeliveryTime())
                .shippingType(ordersSubmitDTO.getShippingType() == null ? 1 : ordersSubmitDTO.getShippingType())
                .shippingFee(fee)
                .build();
        orderMapper.insert(order);

        for (OrderDetail detail : orderDetailList) {
            detail.setOrderId(order.getId());
        }
        orderDetailMapper.insertBatch(orderDetailList);
        shoppingCartMapper.deleteByUserId(userId);

        notifyNewOrder(order.getNumber(), totalAmount);
        log.info("用户下单成功：userId={}, orderNo={}, amount={}", userId, order.getNumber(), totalAmount);
        return OrderSubmitVO.builder()
                .id(order.getId())
                .orderNumber(order.getNumber())
                .orderAmount(order.getAmount())
                .orderTime(order.getOrderTime())
                .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public OrderPaymentVO payment(OrdersPaymentDTO ordersPaymentDTO) {
        Long userId = requireUserId();
        if (ordersPaymentDTO == null || !StringUtils.hasText(ordersPaymentDTO.getOrderNumber())) {
            throw new OrderBusinessException(MallMessageConstant.ORDER_NUMBER_REQUIRED);
        }
        Orders order = orderMapper.getByNumberAndUserId(ordersPaymentDTO.getOrderNumber(), userId);
        if (order == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        if (!OrderStatusConstant.PENDING_PAYMENT.equals(order.getStatus())) {
            throw new OrderBusinessException(MessageConstant.ORDER_STATUS_ERROR);
        }
        int payMethod = ordersPaymentDTO.getPayMethod() == null ? 1 : ordersPaymentDTO.getPayMethod();
        LocalDateTime now = LocalDateTime.now();
        Orders update = Orders.builder()
                .id(order.getId())
                .status(OrderStatusConstant.PENDING_SHIPMENT)
                .payStatus(PayStatusConstant.PAID)
                .payMethod(payMethod)
                .checkoutTime(now)
                .build();
        orderMapper.update(update);
        log.info("模拟支付成功：orderNo={}, tradeNo={}", order.getNumber(), "MOCKPAY" + order.getNumber());
        return OrderPaymentVO.builder()
                .orderNumber(order.getNumber())
                .payStatus(PayStatusConstant.PAID)
                .payMethod(payMethod)
                .payTime(now)
                .tradeNo("MOCKPAY" + order.getNumber())
                .build();
    }

    @Override
    public PageResult pageQueryForUser(int pageNum, int pageSize, Integer status) {
        Long userId = requireUserId();
        PageHelper.startPage(pageNum, pageSize);
        OrdersPageQueryDTO queryDTO = new OrdersPageQueryDTO();
        queryDTO.setUserId(userId);
        queryDTO.setStatus(status);
        Page<Orders> page = orderMapper.pageQuery(queryDTO);
        List<OrderVO> list = page.getResult().stream().map(this::buildOrderVO).collect(Collectors.toList());
        return new PageResult(page.getTotal(), list);
    }

    @Override
    public OrderVO detailsForUser(Long id) {
        Long userId = requireUserId();
        Orders order = orderMapper.getById(id);
        if (order == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        if (!userId.equals(order.getUserId())) {
            throw new OrderBusinessException(MallMessageConstant.ORDER_NOT_BELONG_TO_USER);
        }
        return buildOrderVO(order);
    }

    @Override
    public OrderVO detailsForUserRef(String orderRef) {
        Long userId = requireUserId();
        return buildOrderVO(resolveUserOrder(userId, orderRef));
    }

    /**
     * 订单号优先，其次尝试按纯数字主键查询；必须属于当前用户
     */
    private Orders resolveUserOrder(Long userId, String orderRef) {
        if (!StringUtils.hasText(orderRef)) {
            throw new OrderBusinessException(MallMessageConstant.ORDER_NUMBER_REQUIRED);
        }
        String ref = orderRef.trim();
        Orders order = orderMapper.getByNumber(ref);
        if (order == null && ref.matches("\\d{1,19}")) {
            try {
                order = orderMapper.getById(Long.parseLong(ref));
            } catch (NumberFormatException ignored) {
                // 非合法主键，保持 order 为 null
            }
        }
        if (order == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        if (!userId.equals(order.getUserId())) {
            throw new OrderBusinessException(MallMessageConstant.ORDER_NOT_BELONG_TO_USER);
        }
        return order;
    }

    @Override
    public OrderVO details(Long id) {
        Orders order = orderMapper.getById(id);
        if (order == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        return buildOrderVO(order);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void userCancelById(Long id) {
        userCancelById(id, "用户取消");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void userCancelById(Long id, String reason) {
        Long userId = requireUserId();
        Orders order = orderMapper.getById(id);
        if (order == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        if (!userId.equals(order.getUserId())) {
            throw new OrderBusinessException(MallMessageConstant.ORDER_NOT_BELONG_TO_USER);
        }
        cancelOrderInternal(order, StringUtils.hasText(reason) ? reason : "用户取消", false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String repetition(Long id) {
        Long userId = requireUserId();
        Orders order = orderMapper.getById(id);
        if (order == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        if (!userId.equals(order.getUserId())) {
            throw new OrderBusinessException(MallMessageConstant.ORDER_NOT_BELONG_TO_USER);
        }
        List<OrderDetail> details = orderDetailMapper.getByOrderId(id);
        int added = 0;
        List<String> skipped = new ArrayList<>();
        for (OrderDetail detail : details) {
            if (detail.getSkuId() == null) {
                skipped.add(detail.getProductName());
                continue;
            }
            ProductSku sku = productSkuMapper.getById(detail.getSkuId());
            Product product = sku == null ? null : productMapper.getById(sku.getSpuId());
            if (sku == null || product == null
                    || !ProductStatusConstant.ON_SALE.equals(sku.getStatus())
                    || !ProductStatusConstant.ON_SALE.equals(product.getStatus())) {
                skipped.add(detail.getProductName());
                continue;
            }
            int quantity = detail.getNumber() == null ? 1 : detail.getNumber();
            ShoppingCart query = ShoppingCart.builder().userId(userId).skuId(sku.getSkuId()).build();
            List<ShoppingCart> existing = shoppingCartMapper.list(query);
            if (!CollectionUtils.isEmpty(existing)) {
                ShoppingCart cart = existing.get(0);
                int newNumber = cart.getNumber() + quantity;
                cart.setNumber(newNumber);
                cart.setAmount(sku.getPrice().multiply(BigDecimal.valueOf(newNumber)));
                shoppingCartMapper.updateNumberById(cart);
            } else {
                shoppingCartMapper.insert(ShoppingCart.builder()
                        .name(buildProductName(product, sku))
                        .image(StringUtils.hasText(sku.getImage()) ? sku.getImage() : product.getImage())
                        .userId(userId)
                        .spuId(product.getSpuId())
                        .skuId(sku.getSkuId())
                        .specJson(sku.getSpecJson())
                        .number(quantity)
                        .amount(sku.getPrice().multiply(BigDecimal.valueOf(quantity)))
                        .createTime(LocalDateTime.now())
                        .build());
            }
            added++;
        }
        if (skipped.isEmpty()) {
            return "已加入购物车";
        }
        if (added == 0) {
            return "商品已下架，无法再次加入购物车：" + String.join("、", skipped);
        }
        return "部分商品已下架并跳过：" + String.join("、", skipped) + "；其余商品已加入购物车";
    }

    @Override
    public void remindShipment(Long id) {
        Long userId = requireUserId();
        Orders order = orderMapper.getById(id);
        if (order == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        if (!userId.equals(order.getUserId())) {
            throw new OrderBusinessException(MallMessageConstant.ORDER_NOT_BELONG_TO_USER);
        }
        if (!OrderStatusConstant.PENDING_SHIPMENT.equals(order.getStatus())) {
            throw new OrderBusinessException(MallMessageConstant.ORDER_CANNOT_REMIND);
        }
        Map<String, Object> map = new HashMap<>();
        map.put("type", 2);
        map.put("orderId", order.getId());
        map.put("content", "订单号：" + order.getNumber() + " 提醒发货");
        sendWebSocketMessage(JSON.toJSONString(map));
    }

    @Override
    public PageResult conditionSearch(OrdersPageQueryDTO ordersPageQueryDTO) {
        PageHelper.startPage(ordersPageQueryDTO.getPage(), ordersPageQueryDTO.getPageSize());
        Page<Orders> page = orderMapper.pageQuery(ordersPageQueryDTO);
        List<OrderVO> list = page.getResult().stream().map(this::buildOrderVO).collect(Collectors.toList());
        return new PageResult(page.getTotal(), list);
    }

    @Override
    public OrderStatisticsVO statistics() {
        OrderStatisticsVO vo = new OrderStatisticsVO();
        vo.setPendingPayment(countStatus(OrderStatusConstant.PENDING_PAYMENT));
        vo.setPendingShipment(countStatus(OrderStatusConstant.PENDING_SHIPMENT));
        vo.setShipped(countStatus(OrderStatusConstant.SHIPPED));
        vo.setCompleted(countStatus(OrderStatusConstant.COMPLETED));
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void ship(Long id, OrdersShipDTO ordersShipDTO) {
        Orders order = orderMapper.getById(id);
        if (order == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        if (!OrderStatusConstant.PENDING_SHIPMENT.equals(order.getStatus())) {
            throw new OrderBusinessException(MallMessageConstant.ORDER_CANNOT_SHIP);
        }
        LocalDateTime now = LocalDateTime.now();
        String company = ordersShipDTO != null && StringUtils.hasText(ordersShipDTO.getShippingCompany())
                ? ordersShipDTO.getShippingCompany().trim() : "模拟快递";
        String trackingNo = ordersShipDTO != null && StringUtils.hasText(ordersShipDTO.getTrackingNo())
                ? ordersShipDTO.getTrackingNo().trim() : "MOCK" + System.currentTimeMillis();
        Orders update = Orders.builder()
                .id(id)
                .status(OrderStatusConstant.SHIPPED)
                .shippingCompany(company)
                .trackingNo(trackingNo)
                .shippedTime(now)
                .build();
        orderMapper.update(update);
        log.info("订单发货：id={}, company={}, trackingNo={}", id, company, trackingNo);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reject(OrdersRejectionDTO ordersRejectionDTO) {
        if (ordersRejectionDTO == null || ordersRejectionDTO.getId() == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        Orders order = orderMapper.getById(ordersRejectionDTO.getId());
        if (order == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        String reason = StringUtils.hasText(ordersRejectionDTO.getMerchantCancelReason())
                ? ordersRejectionDTO.getMerchantCancelReason().trim() : "商家取消订单";
        cancelOrderInternal(order, reason, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancel(OrdersCancelDTO ordersCancelDTO) {
        if (ordersCancelDTO == null || ordersCancelDTO.getId() == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        Orders order = orderMapper.getById(ordersCancelDTO.getId());
        if (order == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        String reason = StringUtils.hasText(ordersCancelDTO.getCancelReason())
                ? ordersCancelDTO.getCancelReason().trim() : "商家取消订单";
        cancelOrderInternal(order, reason, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void complete(Long id) {
        Orders order = orderMapper.getById(id);
        if (order == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        if (!OrderStatusConstant.SHIPPED.equals(order.getStatus())) {
            throw new OrderBusinessException(MallMessageConstant.ORDER_CANNOT_COMPLETE);
        }
        Orders update = Orders.builder()
                .id(id)
                .status(OrderStatusConstant.COMPLETED)
                .receiveTime(LocalDateTime.now())
                .build();
        orderMapper.update(update);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelTimeoutOrders() {
        LocalDateTime threshold = LocalDateTime.now().minusMinutes(15);
        List<Orders> orders = orderMapper.getByStatusAndOrderTime(OrderStatusConstant.PENDING_PAYMENT, threshold);
        if (CollectionUtils.isEmpty(orders)) {
            return;
        }
        for (Orders order : orders) {
            cancelOrderInternal(order, "支付超时，自动取消", false);
            log.info("支付超时自动取消订单：{}", order.getNumber());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void autoCompleteShippedOrders() {
        LocalDateTime threshold = LocalDateTime.now().minusMinutes(60);
        List<Orders> orders = orderMapper.getByStatusAndOrderTime(OrderStatusConstant.SHIPPED, threshold);
        if (CollectionUtils.isEmpty(orders)) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        for (Orders order : orders) {
            Orders update = Orders.builder()
                    .id(order.getId())
                    .status(OrderStatusConstant.COMPLETED)
                    .receiveTime(now)
                    .build();
            orderMapper.update(update);
        }
    }

    /**
     * 取消订单统一逻辑：状态 1/2 可取消；回补库存；已支付则标记已退款
     */
    private void cancelOrderInternal(Orders order, String reason, boolean merchantReason) {
        if (!OrderStatusConstant.PENDING_PAYMENT.equals(order.getStatus())
                && !OrderStatusConstant.PENDING_SHIPMENT.equals(order.getStatus())) {
            throw new OrderBusinessException(MallMessageConstant.ORDER_CANNOT_CANCEL);
        }
        List<OrderDetail> details = orderDetailMapper.getByOrderId(order.getId());
        if (!CollectionUtils.isEmpty(details)) {
            for (OrderDetail detail : details) {
                if (detail.getSkuId() != null && detail.getNumber() != null && detail.getNumber() > 0) {
                    productSkuMapper.restoreStock(detail.getSkuId(), detail.getNumber());
                }
            }
        }
        Orders update = Orders.builder()
                .id(order.getId())
                .status(OrderStatusConstant.CANCELLED)
                .cancelTime(LocalDateTime.now())
                .build();
        if (merchantReason) {
            update.setMerchantCancelReason(reason);
        } else {
            update.setCancelReason(reason);
        }
        if (PayStatusConstant.PAID.equals(order.getPayStatus())) {
            update.setPayStatus(PayStatusConstant.REFUNDED);
        }
        orderMapper.update(update);
        log.info("订单取消：orderNo={}, reason={}, refunded={}", order.getNumber(), reason,
                PayStatusConstant.PAID.equals(order.getPayStatus()));
    }

    private OrderVO buildOrderVO(Orders order) {
        OrderVO orderVO = new OrderVO();
        BeanUtils.copyProperties(order, orderVO);
        List<OrderDetail> details = orderDetailMapper.getByOrderId(order.getId());
        orderVO.setOrderDetailList(details);
        orderVO.setOrderItems(buildOrderItems(details));
        return orderVO;
    }

    private String buildOrderItems(List<OrderDetail> details) {
        if (CollectionUtils.isEmpty(details)) {
            return "";
        }
        return details.stream()
                .map(d -> {
                    String spec = StringUtils.hasText(d.getSpecJson()) && !"{}".equals(d.getSpecJson())
                            ? "(" + d.getSpecJson() + ")" : "";
                    return d.getProductName() + spec + " x" + d.getNumber();
                })
                .collect(Collectors.joining("; "));
    }

    private Integer countStatus(Integer status) {
        Integer count = orderMapper.countStatus(status);
        return count == null ? 0 : count;
    }

    private String buildProductName(Product product, ProductSku sku) {
        String productName = product.getName();
        String skuName = sku.getName();
        if (!StringUtils.hasText(skuName) || skuName.equals(productName)) {
            return productName;
        }
        if (skuName.startsWith(productName)) {
            return skuName;
        }
        return productName + " " + skuName;
    }

    private String fullAddress(AddressBook addressBook) {
        StringBuilder sb = new StringBuilder();
        if (StringUtils.hasText(addressBook.getProvinceName())) {
            sb.append(addressBook.getProvinceName());
        }
        if (StringUtils.hasText(addressBook.getCityName())) {
            sb.append(addressBook.getCityName());
        }
        if (StringUtils.hasText(addressBook.getDistrictName())) {
            sb.append(addressBook.getDistrictName());
        }
        if (StringUtils.hasText(addressBook.getDetail())) {
            sb.append(addressBook.getDetail());
        }
        return sb.toString();
    }

    private String generateOrderNumber(LocalDateTime now) {
        return ORDER_NUMBER_FORMATTER.format(now) + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }

    private void notifyNewOrder(String orderNumber, BigDecimal amount) {
        Map<String, Object> map = new HashMap<>();
        map.put("type", 1);
        map.put("orderId", orderNumber);
        map.put("content", "新订单：" + orderNumber + "，金额：" + amount);
        sendWebSocketMessage(JSON.toJSONString(map));
    }

    private void sendWebSocketMessage(String message) {
        if (webSocketServer == null) {
            return;
        }
        try {
            webSocketServer.sendToAllClient(message);
        } catch (Exception e) {
            log.warn("WebSocket 通知失败：{}", e.getMessage());
        }
    }

    private Long requireUserId() {
        Long userId = BaseContext.getCurrentId();
        if (userId == null) {
            throw new UserNotLoginException();
        }
        return userId;
    }
}
