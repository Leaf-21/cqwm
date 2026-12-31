package com.sky.mapper;

import com.sky.entity.OrderDetail;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface OrderDetailMapper {

    /**
     * 批量插入订单明细数据
     */
    void insertBatch(@Param("orderDetailList") List<OrderDetail> orderDetailList);

    /**
     * 查询订单明细
     */
    List<OrderDetail> getByOrderId(@Param("orderId") Long orderId);

    /**
     * 统计某商品被订单引用的明细数
     */
    Integer countByProductId(@Param("productId") Long productId);
}
