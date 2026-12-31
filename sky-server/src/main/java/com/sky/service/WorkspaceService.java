package com.sky.service;

import com.sky.vo.BusinessDataVO;
import com.sky.vo.ComboOverViewVO;
import com.sky.vo.OrderOverViewVO;
import com.sky.vo.ProductOverViewVO;

import java.time.LocalDateTime;

public interface WorkspaceService {

    /**
     * 根据时间段统计营业数据
     */
    BusinessDataVO getBusinessData(LocalDateTime begin, LocalDateTime end);

    /**
     * 查询订单管理数据
     */
    OrderOverViewVO getOrderOverView();

    /**
     * 查询商品总览
     */
    ProductOverViewVO getProductOverView();

    /**
     * 查询组合套餐总览
     */
    ComboOverViewVO getComboOverView();
}
