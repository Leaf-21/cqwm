package com.sky.constant;

/**
 * 商城业务提示常量（不修改原有外卖语义常量）
 */
public class MallMessageConstant {
    public static final String CATEGORY_HAS_PRODUCTS = "当前分类关联了商品，不能删除";
    public static final String PRODUCT_NOT_FOUND = "商品不存在";
    public static final String PRODUCT_NOT_ON_SALE = "商品已下架";
    public static final String PRODUCT_ON_SALE_CANNOT_DELETE = "上架中的商品不能删除";
    public static final String PRODUCT_ALREADY_EXISTS = "商品名称已存在";
    public static final String PRODUCT_SKU_REQUIRED = "商品至少需要一个 SKU";
    public static final String PRODUCT_SKU_NOT_FOUND = "商品规格不存在";
    public static final String PRODUCT_SKU_NOT_ON_SALE = "商品规格已下架";
    public static final String PRODUCT_SKU_BE_RELATED_BY_COMBO = "商品规格已被组合套餐引用，不能删除";
    public static final String PRODUCT_SKU_INVALID = "SKU 价格或库存不合法";
    public static final String STOCK_NOT_ENOUGH = "商品库存不足：";
    public static final String COMBO_NOT_FOUND = "组合套餐不存在";
    public static final String COMBO_NOT_ON_SALE = "组合套餐已下架";
    public static final String COMBO_ON_SALE_CANNOT_DELETE = "上架中的组合套餐不能删除";
    public static final String COMBO_BE_RELATED_BY_ORDER = "组合套餐已被订单引用，不能删除";
    public static final String COMBO_ENABLE_FAILED = "组合套餐内包含未上架商品，无法上架";
    public static final String COMBO_ITEM_REQUIRED = "组合套餐至少包含一个商品规格";
    public static final String COMBO_ITEM_SKU_NOT_FOUND = "组合套餐内的商品规格不存在";
    public static final String CART_SKU_REQUIRED = "加购必须指定 skuId";
    public static final String CART_ITEM_NOT_FOUND = "购物车中不存在该商品规格";
    public static final String ADDRESS_NOT_BELONG_TO_USER = "收货地址不属于当前用户";
    public static final String ORDER_NOT_BELONG_TO_USER = "无权操作该订单";
    public static final String ORDER_CANNOT_CANCEL = "当前订单状态不允许取消";
    public static final String ORDER_CANNOT_SHIP = "当前订单状态不允许发货";
    public static final String ORDER_CANNOT_COMPLETE = "当前订单状态不允许完成";
    public static final String ORDER_CANNOT_REMIND = "当前订单状态不允许提醒发货";
    public static final String ORDER_NUMBER_REQUIRED = "订单号不能为空";
    public static final String REMIND_SHIPMENT_SUCCESS = "已提醒商家发货";
}
