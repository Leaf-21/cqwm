package com.sky.ai.chat;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 订单意图识别与订单号/取消原因提取（用于工具先行兜底与取消操作安全护栏）
 */
@Component
public class OrderIntentDetector {

    private static final Pattern ORDER_NUMBER = Pattern.compile("(?<!\\d)\\d{8,20}(?!\\d)");
    private static final Pattern ORDER_REF = Pattern.compile("订单(?:号|编号|ID|id)?\\s*[:：#]?\\s*(\\d{1,20})");
    private static final Pattern GREETING = Pattern.compile(
            "^(你好|您好|hi|hello|嗨|在吗|谢谢|感谢|你好呀|早上好|晚上好)[!！。.?？~～\\s]*$",
            Pattern.CASE_INSENSITIVE);

    public OrderIntent detect(String message) {
        if (!StringUtils.hasText(message)) {
            return OrderIntent.NONE;
        }
        String text = message.trim();
        String lower = text.toLowerCase(Locale.ROOT);
        boolean hasOrderNumber = ORDER_NUMBER.matcher(text).find();
        boolean mentionsOrder = text.contains("订单") || lower.contains("order");
        boolean mentionsCancel = text.contains("取消") && (mentionsOrder || hasOrderNumber
                || text.contains("不要了") || text.contains("退掉") || text.contains("不想要了"));

        if (mentionsCancel) {
            return OrderIntent.CANCEL_ORDER;
        }
        if (hasOrderNumber) {
            return OrderIntent.QUERY_ORDER;
        }
        // 规则/政策类问题优先走规则知识库，避免误触发订单工具
        if (isRuleLikeQuestion(text)) {
            return OrderIntent.NONE;
        }
        if (mentionsOrder) {
            boolean queryCue = containsAny(text, "查", "状态", "详情", "物流", "快递", "发货", "到哪", "进度",
                    "金额", "我的订单", "编号", "订单号", "怎么样", "情况", "什么时候发", "发出");
            if (queryCue) {
                return OrderIntent.QUERY_ORDER;
            }
        }
        if ((text.contains("物流") || text.contains("快递"))
                && containsAny(text, "我的", "查", "到哪", "进度")) {
            return OrderIntent.QUERY_ORDER;
        }
        return OrderIntent.NONE;
    }

    /**
     * 提取订单号（长数字优先，其次“订单 123”形式）；提取不到返回 null
     */
    public String extractOrderRef(String message) {
        if (!StringUtils.hasText(message)) {
            return null;
        }
        Matcher numberMatcher = ORDER_NUMBER.matcher(message);
        if (numberMatcher.find()) {
            return numberMatcher.group();
        }
        Matcher refMatcher = ORDER_REF.matcher(message);
        if (refMatcher.find()) {
            return refMatcher.group(1);
        }
        return null;
    }

    public String extractCancelReason(String message) {
        if (!StringUtils.hasText(message)) {
            return "用户取消";
        }
        if (message.contains("不想要")) {
            return "用户不想要了";
        }
        if (message.contains("买错")) {
            return "用户买错了";
        }
        if (message.contains("地址") && (message.contains("错") || message.contains("改"))) {
            return "用户地址填写错误";
        }
        if (message.contains("重复下单") || message.contains("下重了") || message.contains("多拍")) {
            return "重复下单";
        }
        return "用户取消";
    }

    public boolean isGreeting(String message) {
        return StringUtils.hasText(message) && GREETING.matcher(message.trim()).matches();
    }

    private boolean isRuleLikeQuestion(String text) {
        return containsAny(text, "规则", "政策", "说明", "退换货", "运费", "多久发货", "发货时效",
                "优惠叠加", "七天无理由", "退款时效", "发票规则");
    }

    private boolean containsAny(String text, String... keywords) {
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }
}
