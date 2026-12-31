package com.sky.ai.chat;

import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 测试用 SseEmitter：捕获事件名与 JSON 数据（不依赖 Servlet 容器）
 */
class CapturingSseEmitter extends SseEmitter {

    static class CapturedEvent {
        private final String name;
        private final Object data;

        CapturedEvent(String name, Object data) {
            this.name = name;
            this.data = data;
        }

        String getName() {
            return name;
        }

        Object getData() {
            return data;
        }
    }

    private final List<CapturedEvent> events = new ArrayList<>();
    private boolean completed;

    @Override
    public void send(SseEventBuilder builder) {
        String currentName = null;
        for (ResponseBodyEmitter.DataWithMediaType item : builder.build()) {
            Object data = item.getData();
            if (data instanceof String) {
                String text = (String) data;
                int eventIndex = text.indexOf("event:");
                if (eventIndex >= 0) {
                    int start = eventIndex + "event:".length();
                    int lineEnd = text.indexOf('\n', start);
                    String rawName = lineEnd >= 0 ? text.substring(start, lineEnd) : text.substring(start);
                    String name = rawName.trim();
                    if (!name.isEmpty()) {
                        currentName = name;
                    }
                }
            } else if (data != null) {
                events.add(new CapturedEvent(currentName, data));
            }
        }
    }

    @Override
    public void complete() {
        this.completed = true;
    }

    List<CapturedEvent> getEvents() {
        return events;
    }

    boolean isCompleted() {
        return completed;
    }

    List<String> eventNames() {
        return events.stream().map(CapturedEvent::getName).collect(Collectors.toList());
    }

    List<Object> payloads(String eventName) {
        return events.stream().filter(e -> eventName.equals(e.getName()))
                .map(CapturedEvent::getData).collect(Collectors.toList());
    }

    @SuppressWarnings("unchecked")
    Map<String, Object> firstPayload(String eventName) {
        List<Object> list = payloads(eventName);
        if (list.isEmpty() || !(list.get(0) instanceof Map)) {
            return new LinkedHashMap<>();
        }
        return (Map<String, Object>) list.get(0);
    }

    String deltaText() {
        StringBuilder sb = new StringBuilder();
        for (Object payload : payloads("delta")) {
            if (payload instanceof Map) {
                Object content = ((Map<?, ?>) payload).get("content");
                if (content != null) {
                    sb.append(content);
                }
            }
        }
        return sb.toString();
    }
}
