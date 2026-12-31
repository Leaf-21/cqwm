package com.sky.mapper;

import com.sky.entity.ShoppingCart;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ShoppingCartMapper {

    /**
     * 条件查询（userId、skuId 可选）
     */
    List<ShoppingCart> list(ShoppingCart shoppingCart);

    /**
     * 更新数量和金额
     */
    void updateNumberById(ShoppingCart shoppingCart);

    /**
     * 插入购物车数据
     */
    void insert(ShoppingCart shoppingCart);

    /**
     * 清空某用户购物车
     */
    void deleteByUserId(@Param("userId") Long userId);

    /**
     * 根据 id 删除
     */
    void deleteById(@Param("id") Long id);

    /**
     * 删除引用了某 SKU 的购物车记录
     */
    void deleteBySkuId(@Param("skuId") Long skuId);
}
