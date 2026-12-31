package com.sky.ai.memory;

import com.alibaba.fastjson.JSON;
import com.sky.constant.ChatConstant;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Redis 对话上下文缓存：
 * key = chat:session:{sessionId}，值为最近 10 轮（20 条）user/assistant JSON 消息，TTL 24 小时。
 * Redis 不可用时降级到进程内 Map，保证对话链路可用。
 */
@Service
@Slf4j
public class RedisChatMemoryServiceImpl implements ChatMemoryService {

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    private final ConcurrentHashMap<String, Deque<ChatTurn>> fallbackMemory = new ConcurrentHashMap<>();

    @Override
    public void appendTurn(String sessionId, String role, String content) {
        ChatTurn turn = new ChatTurn(role, content == null ? "" : content);
        appendFallback(sessionId, turn);
        String key = ChatConstant.SESSION_KEY_PREFIX + sessionId;
        try {
            String json = JSON.toJSONString(turn);
            stringRedisTemplate.opsForList().rightPush(key, json);
            stringRedisTemplate.opsForList().trim(key, -ChatConstant.MAX_MEMORY_MESSAGES, -1);
            stringRedisTemplate.expire(key, ChatConstant.SESSION_TTL_HOURS, TimeUnit.HOURS);
        } catch (Exception e) {
            log.warn("写入 Redis 对话上下文失败，已降级为内存缓存：sessionId={}, err={}", sessionId, e.getMessage());
        }
    }

    @Override
    public List<ChatTurn> getRecent(String sessionId) {
        String key = ChatConstant.SESSION_KEY_PREFIX + sessionId;
        try {
            List<String> values = stringRedisTemplate.opsForList().range(key, 0, -1);
            if (!CollectionUtils.isEmpty(values)) {
                List<ChatTurn> turns = new ArrayList<>();
                for (String value : values) {
                    ChatTurn turn = JSON.parseObject(value, ChatTurn.class);
                    if (turn != null && turn.getRole() != null) {
                        turns.add(turn);
                    }
                }
                return turns;
            }
        } catch (Exception e) {
            log.warn("读取 Redis 对话上下文失败，已降级为内存缓存：sessionId={}, err={}", sessionId, e.getMessage());
        }
        return getFallback(sessionId);
    }

    @Override
    public void clear(String sessionId) {
        fallbackMemory.remove(sessionId);
        try {
            stringRedisTemplate.delete(ChatConstant.SESSION_KEY_PREFIX + sessionId);
        } catch (Exception e) {
            log.warn("清理 Redis 对话上下文失败：sessionId={}, err={}", sessionId, e.getMessage());
        }
    }

    private void appendFallback(String sessionId, ChatTurn turn) {
        Deque<ChatTurn> deque = fallbackMemory.computeIfAbsent(sessionId, k -> new ArrayDeque<>());
        synchronized (deque) {
            deque.addLast(turn);
            while (deque.size() > ChatConstant.MAX_MEMORY_MESSAGES) {
                deque.removeFirst();
            }
        }
    }

    private List<ChatTurn> getFallback(String sessionId) {
        Deque<ChatTurn> deque = fallbackMemory.get(sessionId);
        if (deque == null) {
            return new ArrayList<>();
        }
        synchronized (deque) {
            return new ArrayList<>(deque);
        }
    }
}
