package com.sky.service.impl;

import com.sky.constant.OrderStatusConstant;
import com.sky.constant.ProductStatusConstant;
import com.sky.constant.ProductTypeConstant;
import com.sky.mapper.OrderMapper;
import com.sky.mapper.ProductMapper;
import com.sky.mapper.UserMapper;
import com.sky.service.WorkspaceService;
import com.sky.vo.BusinessDataVO;
import com.sky.vo.ComboOverViewVO;
import com.sky.vo.OrderOverViewVO;
import com.sky.vo.ProductOverViewVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Service
@Slf4j
public class WorkspaceServiceImpl implements WorkspaceService {

    @Autowired
    private OrderMapper orderMapper;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private ProductMapper productMapper;

    @Override
    public BusinessDataVO getBusinessData(LocalDateTime begin, LocalDateTime end) {
        Map map = new HashMap();
        map.put("begin", begin);
        map.put("end", end);

        Integer totalOrderCount = orderMapper.countByMap(map);
        totalOrderCount = totalOrderCount == null ? 0 : totalOrderCount;

        map.put("status", OrderStatusConstant.COMPLETED);
        Double turnover = orderMapper.sumByMap(map);
        turnover = turnover == null ? 0.0 : turnover;

        Integer validOrderCount = orderMapper.countByMap(map);
        validOrderCount = validOrderCount == null ? 0 : validOrderCount;

        Double orderCompletionRate = 0.0;
        Double unitPrice = 0.0;
        if (totalOrderCount != 0) {
            orderCompletionRate = validOrderCount.doubleValue() / totalOrderCount;
        }
        if (validOrderCount != 0) {
            unitPrice = turnover / validOrderCount;
        }

        Map userMap = new HashMap();
        userMap.put("begin", begin);
        userMap.put("end", end);
        Integer newUsers = userMapper.countByMap(userMap);
        newUsers = newUsers == null ? 0 : newUsers;

        return BusinessDataVO.builder()
                .turnover(turnover)
                .validOrderCount(validOrderCount)
                .orderCompletionRate(orderCompletionRate)
                .unitPrice(unitPrice)
                .newUsers(newUsers)
                .build();
    }

    @Override
    public OrderOverViewVO getOrderOverView() {
        Integer pendingPayment = safeCount(orderMapper.countStatus(OrderStatusConstant.PENDING_PAYMENT));
        Integer pendingShipment = safeCount(orderMapper.countStatus(OrderStatusConstant.PENDING_SHIPMENT));
        Integer shipped = safeCount(orderMapper.countStatus(OrderStatusConstant.SHIPPED));
        Integer completed = safeCount(orderMapper.countStatus(OrderStatusConstant.COMPLETED));
        Integer cancelled = safeCount(orderMapper.countStatus(OrderStatusConstant.CANCELLED));

        return OrderOverViewVO.builder()
                .waitingOrders(pendingShipment)
                .deliveredOrders(shipped)
                .completedOrders(completed)
                .cancelledOrders(cancelled)
                .allOrders(pendingPayment + pendingShipment + shipped + completed + cancelled)
                .build();
    }

    @Override
    public ProductOverViewVO getProductOverView() {
        Integer onSale = safeCount(productMapper.countByStatusAndType(ProductStatusConstant.ON_SALE, ProductTypeConstant.NORMAL));
        Integer offShelf = safeCount(productMapper.countByStatusAndType(ProductStatusConstant.OFF_SHELF, ProductTypeConstant.NORMAL));
        return ProductOverViewVO.builder()
                .onSale(onSale)
                .offShelf(offShelf)
                .build();
    }

    @Override
    public ComboOverViewVO getComboOverView() {
        Integer onSale = safeCount(productMapper.countByStatusAndType(ProductStatusConstant.ON_SALE, ProductTypeConstant.COMBO));
        Integer offShelf = safeCount(productMapper.countByStatusAndType(ProductStatusConstant.OFF_SHELF, ProductTypeConstant.COMBO));
        return ComboOverViewVO.builder()
                .onSale(onSale)
                .offShelf(offShelf)
                .build();
    }

    private Integer safeCount(Integer count) {
        return count == null ? 0 : count;
    }
}
