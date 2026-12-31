package com.sky.ai.tool;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 声明一个可被 LLM Function Calling 调用的业务工具
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AiTool {

    /**
     * 工具名，为空时使用 Java 方法名
     */
    String name() default "";

    /**
     * 工具能力与调用时机说明（会作为 OpenAI tools[].function.description 发送给模型）
     */
    String description();
}
