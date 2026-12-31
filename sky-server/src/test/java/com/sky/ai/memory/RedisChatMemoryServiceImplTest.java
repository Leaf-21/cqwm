package com.sky.ai.memory;

import com.alibaba.fastjson.JSON;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.ListOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RedisChatMemoryServiceImplTest {

    private StringRedisTemplate redisTemplate;
    private ListOperations<String, String> listOperations;
    private RedisChatMemoryServiceImpl memoryService;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        listOperations = mock(ListOperations.class);
        when(redisTemplate.opsForList()).thenReturn(listOperations);
        memoryService = new RedisChatMemoryServiceImpl();
        ReflectionTestUtils.setField(memoryService, "stringRedisTemplate", redisTemplate);
    }

    @Test
    void appendTurn_writesKeyAndTrimsAndSetsTtl() {
        memoryService.appendTurn("s1", "user", "你好");

        ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
        verify(listOperations).rightPush(eq("chat:session:s1"), jsonCaptor.capture());
        ChatTurn turn = JSON.parseObject(jsonCaptor.getValue(), ChatTurn.class);
        assertThat(turn.getRole()).isEqualTo("user");
        assertThat(turn.getContent()).isEqualTo("你好");
        verify(listOperations).trim("chat:session:s1", -20, -1);
        verify(redisTemplate).expire("chat:session:s1", 24L, TimeUnit.HOURS);
    }

    @Test
    void getRecent_parsesRedisTurnsInOrder() {
        String a = JSON.toJSONString(new ChatTurn("user", "q1"));
        String b = JSON.toJSONString(new ChatTurn("assistant", "a1"));
        when(listOperations.range("chat:session:s1", 0, -1)).thenReturn(Arrays.asList(a, b));

        List<ChatTurn> turns = memoryService.getRecent("s1");

        assertThat(turns).hasSize(2);
        assertThat(turns.get(0).getContent()).isEqualTo("q1");
        assertThat(turns.get(1).getRole()).isEqualTo("assistant");
    }

    @Test
    void appendAndRead_fallBackToMemoryWhenRedisFails() {
        when(listOperations.range(eq("chat:session:s2"), eq(0L), eq(-1L))).thenThrow(new RuntimeException("redis down"));
        doThrow(new RuntimeException("redis down")).when(listOperations).rightPush(eq("chat:session:s2"), anyString());

        memoryService.appendTurn("s2", "user", "离线问题");
        memoryService.appendTurn("s2", "assistant", "离线回答");

        List<ChatTurn> turns = memoryService.getRecent("s2");
        assertThat(turns).hasSize(2);
        assertThat(turns.get(0).getContent()).isEqualTo("离线问题");
        assertThat(turns.get(1).getContent()).isEqualTo("离线回答");
    }

    @Test
    void clear_removesRedisKeyAndFallback() {
        when(listOperations.range("chat:session:s3", 0, -1)).thenReturn(Collections.emptyList());
        doThrow(new RuntimeException("down")).when(listOperations).rightPush(eq("chat:session:s3"), anyString());
        memoryService.appendTurn("s3", "user", "x");
        assertThat(memoryService.getRecent("s3")).hasSize(1);

        memoryService.clear("s3");

        verify(redisTemplate).delete("chat:session:s3");
        when(listOperations.range("chat:session:s3", 0, -1)).thenReturn(Collections.emptyList());
        assertThat(memoryService.getRecent("s3")).isEmpty();
    }
}
