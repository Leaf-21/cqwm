package com.sky.ai.tool;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 声明工具方法参数（显式 name 避免依赖编译参数 -parameters）
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface AiToolParam {

    String name();

    String description() default "";

    boolean required() default true;
}
