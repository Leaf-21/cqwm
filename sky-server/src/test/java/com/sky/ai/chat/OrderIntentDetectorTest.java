package com.sky.ai.chat;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OrderIntentDetectorTest {

    private final OrderIntentDetector detector = new OrderIntentDetector();

    @Test
    void detect_orderNumberQuery() {
        String msg = "帮我查一下订单 20250101001 的状态";
        assertThat(detector.detect(msg)).isEqualTo(OrderIntent.QUERY_ORDER);
        assertThat(detector.extractOrderRef(msg)).isEqualTo("20250101001");
    }

    @Test
    void detect_cancelOrderWithReason() {
        String msg = "帮我取消订单 20250101002，我不想要了";
        assertThat(detector.detect(msg)).isEqualTo(OrderIntent.CANCEL_ORDER);
        assertThat(detector.extractOrderRef(msg)).isEqualTo("20250101002");
        assertThat(detector.extractCancelReason(msg)).isEqualTo("用户不想要了");
    }

    @Test
    void detect_shortOrderIdAndMissingRef() {
        assertThat(detector.detect("订单 123 的状态怎么样")).isEqualTo(OrderIntent.QUERY_ORDER);
        assertThat(detector.extractOrderRef("订单 123 的状态怎么样")).isEqualTo("123");
        assertThat(detector.detect("帮我查一下我的订单状态")).isEqualTo(OrderIntent.QUERY_ORDER);
        assertThat(detector.extractOrderRef("帮我查一下我的订单状态")).isNull();
    }

    @Test
    void detect_ruleAndProductQuestionsStayNone() {
        assertThat(detector.detect("拆封后还能退吗")).isEqualTo(OrderIntent.NONE);
        assertThat(detector.detect("多久发货？运费怎么算")).isEqualTo(OrderIntent.NONE);
        assertThat(detector.detect("订单退款规则是什么")).isEqualTo(OrderIntent.NONE);
        assertThat(detector.detect("这款面霜敏感肌能用吗")).isEqualTo(OrderIntent.NONE);
        assertThat(detector.detect("有没有适合敏感肌的保湿面霜")).isEqualTo(OrderIntent.NONE);
    }

    @Test
    void greetingDetection() {
        assertThat(detector.isGreeting("你好")).isTrue();
        assertThat(detector.isGreeting("您好！")).isTrue();
        assertThat(detector.isGreeting("hello")).isTrue();
        assertThat(detector.isGreeting("你好，我想问一下面霜")).isFalse();
    }
}
