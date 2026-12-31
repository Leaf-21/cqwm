package com.sky.ai.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sky.context.BaseContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.lang.reflect.InvocationTargetException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 执行 @AiTool 方法：参数 JSON 映射、BaseContext 用户上下文绑定、结果 JSON 序列化
 */
@Component
@Slf4j
public class ToolInvoker {

    @Autowired
    private ToolRegistry toolRegistry;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 执行工具并返回 JSON 字符串；业务/参数错误转换为 {"success":false,"message":"..."}，不抛给模型
     */
    public String invoke(Long userId, String toolName, String argumentsJson) {
        ToolRegistry.ToolMethod tool = toolRegistry.getTool(toolName);
        if (tool == null) {
            return errorJson("未知工具：" + toolName);
        }
        boolean contextSet = false;
        try {
            JsonNode args = StringUtils.hasText(argumentsJson) ? objectMapper.readTree(argumentsJson) : objectMapper.createObjectNode();
            if (args == null || !args.isObject()) {
                args = objectMapper.createObjectNode();
            }
            Object[] values = new Object[tool.getParams().size()];
            for (int i = 0; i < tool.getParams().size(); i++) {
                ToolRegistry.ToolParam param = tool.getParams().get(i);
                JsonNode node = args.get(param.getName());
                if (node == null || node.isNull()) {
                    if (param.isRequired()) {
                        return errorJson("缺少必填参数：" + param.getName());
                    }
                    values[i] = null;
                } else {
                    values[i] = convert(node, param.getJavaType());
                }
            }
            if (userId != null) {
                BaseContext.setCurrentId(userId);
                contextSet = true;
            }
            Object result = tool.getMethod().invoke(tool.getBean(), values);
            if (result == null) {
                return "null";
            }
            return result instanceof String ? (String) result : objectMapper.writeValueAsString(result);
        } catch (InvocationTargetException e) {
            Throwable target = e.getTargetException() == null ? e : e.getTargetException();
            log.warn("AI 工具 {} 执行异常：{}", toolName, target.getMessage());
            return errorJson("工具执行失败：" + (target.getMessage() == null ? target.getClass().getSimpleName() : target.getMessage()));
        } catch (Exception e) {
            log.warn("AI 工具 {} 调用失败：{}", toolName, e.getMessage());
            return errorJson("工具调用失败：" + e.getMessage());
        } finally {
            if (contextSet) {
                BaseContext.removeCurrentId();
            }
        }
    }

    private Object convert(JsonNode node, Class<?> type) {
        if (type == String.class) {
            return node.asText();
        }
        if (type == Long.class || type == long.class) {
            return node.isNumber() ? node.asLong() : Long.parseLong(node.asText().trim());
        }
        if (type == Integer.class || type == int.class) {
            return node.isNumber() ? node.asInt() : Integer.parseInt(node.asText().trim());
        }
        if (type == Boolean.class || type == boolean.class) {
            return node.asBoolean();
        }
        return objectMapper.convertValue(node, type);
    }

    private String errorJson(String message) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("success", false);
        map.put("message", message);
        try {
            return objectMapper.writeValueAsString(map);
        } catch (Exception e) {
            return "{\"success\":false,\"message\":\"工具执行失败\"}";
        }
    }
}
