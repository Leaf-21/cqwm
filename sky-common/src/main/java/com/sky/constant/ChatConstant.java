package com.sky.constant;

/**
 * 智能导购/客服对话常量
 */
public class ChatConstant {
    public static final String SESSION_KEY_PREFIX = "chat:session:";
    public static final int MAX_ROUNDS = 10;
    public static final int MAX_MEMORY_MESSAGES = MAX_ROUNDS * 2;
    public static final long SESSION_TTL_HOURS = 24L;

    public static final String DEFAULT_TITLE = "新对话";
    public static final String REFUSAL_TEXT = "知识库中暂无相关信息";
    public static final String GREETING_TEXT = "你好，我是商城导购与客服助手，可以帮你查询订单、推荐商品或解答退换货规则。";
    public static final String ASK_ORDER_NUMBER_TEXT = "请提供需要查询的订单号（例如 20250101001），我才能为你查询或取消订单。";
}
