package com.sky.mapper;

import com.github.pagehelper.Page;
import com.sky.dto.GoodsSalesDTO;
import com.sky.dto.OrdersPageQueryDTO;
import com.sky.entity.Orders;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Mapper
public interface OrderMapper {

    /**
     * 插入订单数据
     */
    void insert(Orders order);

    /**
     * 根据订单号和用户id查询订单
     */
    Orders getByNumberAndUserId(@Param("orderNumber") String orderNumber, @Param("userId") Long userId);

    /**
     * 根据订单号查询订单
     */
    Orders getByNumber(@Param("number") String number);

    /**
     * 修改订单信息
     */
    void update(Orders orders);

    /**
     * 分页条件查询
     */
    Page<Orders> pageQuery(OrdersPageQueryDTO ordersPageQueryDTO);

    /**
     * 根据id查询订单
     */
    Orders getById(Long id);

    /**
     * 根据状态统计订单数量
     */
    Integer countStatus(Integer status);

    /**
     * 根据状态和下单时间查询订单（order_time < orderTime）
     */
    List<Orders> getByStatusAndOrderTime(@Param("status") Integer status, @Param("orderTime") LocalDateTime orderTime);

    /**
     * 根据动态条件统计营业额
     */
    Double sumByMap(Map map);

    /**
     * 根据动态条件统计订单数量
     */
    Integer countByMap(Map map);

    /**
     * 查询商品销量排名
     */
    List<GoodsSalesDTO> getSalesTop10(@Param("begin") LocalDateTime begin, @Param("end") LocalDateTime end);
}
