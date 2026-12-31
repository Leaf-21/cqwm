package com.sky.constant;

/**
 * 检索域常量
 */
public class RetrievalDomainConstant {
    public static final String PRODUCT = "product";
    public static final String RULE = "rule";

    public static boolean isValid(String domain) {
        return PRODUCT.equals(domain) || RULE.equals(domain);
    }
}
