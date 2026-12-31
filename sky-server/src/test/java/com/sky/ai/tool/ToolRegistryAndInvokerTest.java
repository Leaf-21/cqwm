package com.sky.ai.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sky.context.BaseContext;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ToolRegistryAndInvokerTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    public static class EchoTools {
        @AiTool(name = "echoUserId", description = "测试工具：回显当前用户与入参")
        public Map<String, Object> echoUserId(
                @AiToolParam(name = "text", description = "文本", required = false) String text) {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("success", true);
            map.put("userId", BaseContext.getCurrentId());
            map.put("text", text);
            return map;
        }
    }

    private ToolRegistry buildRegistry() {
        OrderTools orderTools = new OrderTools();
        ProductTools productTools = new ProductTools();
        EchoTools echoTools = new EchoTools();
        Map<String, Object> beans = new LinkedHashMap<>();
        beans.put("orderTools", orderTools);
        beans.put("productTools", productTools);
        beans.put("echoTools", echoTools);
        ApplicationContext context = mock(ApplicationContext.class);
        when(context.getBeansWithAnnotation(any())).thenReturn(beans);
        ToolRegistry registry = new ToolRegistry();
        ReflectionTestUtils.setField(registry, "applicationContext", context);
        registry.refresh();
        return registry;
    }

    @Test
    @SuppressWarnings("unchecked")
    void registry_scansAnnotationsAndBuildsOpenAiSchema() {
        ToolRegistry registry = buildRegistry();

        assertThat(registry.size()).isEqualTo(4);
        assertThat(registry.getTool("queryOrder")).isNotNull();
        assertThat(registry.getTool("cancelOrder")).isNotNull();
        assertThat(registry.getTool("searchProductByKeyword")).isNotNull();

        List<Map<String, Object>> definitions = registry.getToolDefinitions();
        Map<String, Object> searchDef = definitions.stream()
                .filter(d -> "searchProductByKeyword".equals(((Map<String, Object>) d.get("function")).get("name")))
                .findFirst().orElseThrow(AssertionError::new);
        Map<String, Object> function = (Map<String, Object>) searchDef.get("function");
        assertThat(searchDef.get("type")).isEqualTo("function");
        assertThat(String.valueOf(function.get("description"))).contains("结构化搜索");
        Map<String, Object> parameters = (Map<String, Object>) function.get("parameters");
        Map<String, Object> properties = (Map<String, Object>) parameters.get("properties");
        assertThat(properties).containsKeys("keyword", "categoryId");
        assertThat((Map<String, Object>) properties.get("keyword")).containsEntry("type", "string");
        assertThat((Map<String, Object>) properties.get("categoryId")).containsEntry("type", "integer");
        assertThat((List<String>) parameters.get("required")).containsExactly("keyword");

        Map<String, Object> cancelDef = definitions.stream()
                .filter(d -> "cancelOrder".equals(((Map<String, Object>) d.get("function")).get("name")))
                .findFirst().orElseThrow(AssertionError::new);
        Map<String, Object> cancelParams = (Map<String, Object>) ((Map<String, Object>) cancelDef.get("function")).get("parameters");
        assertThat((List<String>) cancelParams.get("required")).containsExactly("orderId");
    }

    @Test
    void invoker_bindsBaseContextConvertsArgsAndCleansUp() throws Exception {
        ToolRegistry registry = buildRegistry();
        ToolInvoker invoker = new ToolInvoker();
        ReflectionTestUtils.setField(invoker, "toolRegistry", registry);

        String json = invoker.invoke(7L, "echoUserId", "{\"text\":\"hello\"}");

        JsonNode node = objectMapper.readTree(json);
        assertThat(node.path("success").asBoolean()).isTrue();
        assertThat(node.path("userId").asLong()).isEqualTo(7L);
        assertThat(node.path("text").asText()).isEqualTo("hello");
        assertThat(BaseContext.getCurrentId()).isNull();
    }

    @Test
    void invoker_missingRequiredParamAndUnknownToolReturnStructuredError() throws Exception {
        ToolRegistry registry = buildRegistry();
        ToolInvoker invoker = new ToolInvoker();
        ReflectionTestUtils.setField(invoker, "toolRegistry", registry);

        JsonNode missing = objectMapper.readTree(invoker.invoke(1L, "queryOrder", "{}"));
        assertThat(missing.path("success").asBoolean()).isFalse();
        assertThat(missing.path("message").asText()).contains("缺少必填参数：orderId");

        JsonNode unknown = objectMapper.readTree(invoker.invoke(1L, "noSuchTool", "{}"));
        assertThat(unknown.path("success").asBoolean()).isFalse();
        assertThat(unknown.path("message").asText()).contains("未知工具");
    }
}
