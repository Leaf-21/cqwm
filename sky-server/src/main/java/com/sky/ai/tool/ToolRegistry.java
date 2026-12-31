package com.sky.ai.tool;

import lombok.extern.slf4j.Slf4j;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Controller;
import org.springframework.stereotype.Repository;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.annotation.PostConstruct;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 扫描 Spring Bean 中标注 @AiTool 的方法，生成 OpenAI Function Calling tools JSON Schema
 */
@Component
@Slf4j
public class ToolRegistry {

    @Autowired
    private ApplicationContext applicationContext;

    private volatile Map<String, ToolMethod> tools = Collections.emptyMap();

    @PostConstruct
    public void init() {
        refresh();
    }

    /**
     * 重新扫描工具（启动时自动执行；单元测试可直接调用）
     */
    public synchronized void refresh() {
        Map<String, ToolMethod> found = new LinkedHashMap<>();
        Map<String, Object> candidates = new LinkedHashMap<>();
        collectBeans(candidates, Component.class);
        collectBeans(candidates, Service.class);
        collectBeans(candidates, Repository.class);
        collectBeans(candidates, Controller.class);
        for (Object bean : candidates.values()) {
            if (bean == null) {
                continue;
            }
            Class<?> beanType = AopUtils.getTargetClass(bean);
            for (Method method : beanType.getMethods()) {
                AiTool toolAnnotation = method.getAnnotation(AiTool.class);
                if (toolAnnotation == null) {
                    continue;
                }
                String name = StringUtils.hasText(toolAnnotation.name()) ? toolAnnotation.name().trim() : method.getName();
                if (found.containsKey(name)) {
                    throw new IllegalStateException("AI 工具名重复：" + name);
                }
                List<ToolParam> params = new ArrayList<>();
                Parameter[] parameters = method.getParameters();
                for (int i = 0; i < parameters.length; i++) {
                    Parameter parameter = parameters[i];
                    AiToolParam paramAnnotation = parameter.getAnnotation(AiToolParam.class);
                    String paramName = paramAnnotation != null && StringUtils.hasText(paramAnnotation.name())
                            ? paramAnnotation.name().trim() : "arg" + i;
                    String description = paramAnnotation == null ? "" : paramAnnotation.description();
                    boolean required = paramAnnotation == null || paramAnnotation.required();
                    params.add(new ToolParam(paramName, jsonType(parameter.getType()), description, required, parameter.getType()));
                }
                method.setAccessible(true);
                found.put(name, new ToolMethod(name, toolAnnotation.description(), bean, method, params));
            }
        }
        this.tools = Collections.unmodifiableMap(found);
        log.info("已注册 AI 工具 {} 个：{}", found.size(), found.keySet());
    }

    private void collectBeans(Map<String, Object> target, Class<? extends java.lang.annotation.Annotation> annotationType) {
        try {
            target.putAll(applicationContext.getBeansWithAnnotation(annotationType));
        } catch (Exception e) {
            log.debug("扫描 {} Bean 失败（忽略）：{}", annotationType.getSimpleName(), e.getMessage());
        }
    }

    public ToolMethod getTool(String name) {
        return tools.get(name);
    }

    public int size() {
        return tools.size();
    }

    /**
     * 生成 OpenAI tools 数组
     */
    public List<Map<String, Object>> getToolDefinitions() {
        List<Map<String, Object>> definitions = new ArrayList<>();
        for (ToolMethod tool : tools.values()) {
            Map<String, Object> function = new LinkedHashMap<>();
            function.put("name", tool.getName());
            function.put("description", tool.getDescription());

            Map<String, Object> parameters = new LinkedHashMap<>();
            parameters.put("type", "object");
            Map<String, Object> properties = new LinkedHashMap<>();
            List<String> required = new ArrayList<>();
            for (ToolParam param : tool.getParams()) {
                Map<String, Object> property = new LinkedHashMap<>();
                property.put("type", param.getJsonType());
                if (StringUtils.hasText(param.getDescription())) {
                    property.put("description", param.getDescription());
                }
                properties.put(param.getName(), property);
                if (param.isRequired()) {
                    required.add(param.getName());
                }
            }
            parameters.put("properties", properties);
            parameters.put("required", required);
            function.put("parameters", parameters);

            Map<String, Object> definition = new LinkedHashMap<>();
            definition.put("type", "function");
            definition.put("function", function);
            definitions.add(definition);
        }
        return definitions;
    }

    private String jsonType(Class<?> type) {
        if (type == String.class || type == Character.class || type == char.class) {
            return "string";
        }
        if (type == Long.class || type == long.class || type == Integer.class || type == int.class
                || type == Short.class || type == short.class) {
            return "integer";
        }
        if (type == Double.class || type == double.class || type == Float.class || type == float.class
                || type == java.math.BigDecimal.class) {
            return "number";
        }
        if (type == Boolean.class || type == boolean.class) {
            return "boolean";
        }
        return "string";
    }

    public static class ToolMethod {
        private final String name;
        private final String description;
        private final Object bean;
        private final Method method;
        private final List<ToolParam> params;

        public ToolMethod(String name, String description, Object bean, Method method, List<ToolParam> params) {
            this.name = name;
            this.description = description;
            this.bean = bean;
            this.method = method;
            this.params = params;
        }

        public String getName() {
            return name;
        }

        public String getDescription() {
            return description;
        }

        public Object getBean() {
            return bean;
        }

        public Method getMethod() {
            return method;
        }

        public List<ToolParam> getParams() {
            return params;
        }
    }

    public static class ToolParam {
        private final String name;
        private final String jsonType;
        private final String description;
        private final boolean required;
        private final Class<?> javaType;

        public ToolParam(String name, String jsonType, String description, boolean required, Class<?> javaType) {
            this.name = name;
            this.jsonType = jsonType;
            this.description = description;
            this.required = required;
            this.javaType = javaType;
        }

        public String getName() {
            return name;
        }

        public String getJsonType() {
            return jsonType;
        }

        public String getDescription() {
            return description;
        }

        public boolean isRequired() {
            return required;
        }

        public Class<?> getJavaType() {
            return javaType;
        }
    }
}
