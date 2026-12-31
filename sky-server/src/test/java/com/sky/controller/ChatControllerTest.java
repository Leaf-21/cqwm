package com.sky.controller;

import com.sky.ai.chat.ChatAgentService;
import com.sky.ai.chat.ChatSessionService;
import com.sky.context.BaseContext;
import com.sky.controller.user.ChatController;
import com.sky.handler.GlobalExceptionHandler;
import com.sky.vo.ChatMessageVO;
import com.sky.vo.ChatSessionVO;
import com.sky.vo.ChatSourceVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDateTime;
import java.util.Collections;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class ChatControllerTest {

    @Mock
    private ChatAgentService chatAgentService;
    @Mock
    private ChatSessionService chatSessionService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        ChatController controller = new ChatController();
        ReflectionTestUtils.setField(controller, "chatAgentService", chatAgentService);
        ReflectionTestUtils.setField(controller, "chatSessionService", chatSessionService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        BaseContext.setCurrentId(1L);
    }

    @AfterEach
    void tearDown() {
        BaseContext.removeCurrentId();
    }

    @Test
    void sessions_returnsRecentSessions() throws Exception {
        ChatSessionVO session = ChatSessionVO.builder().id("s1").title("查订单").messageCount(4)
                .lastMessageTime(LocalDateTime.now()).createTime(LocalDateTime.now()).build();
        when(chatSessionService.listSessions(1L)).thenReturn(Collections.singletonList(session));

        mockMvc.perform(get("/user/chat/sessions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.data[0].id").value("s1"))
                .andExpect(jsonPath("$.data[0].title").value("查订单"))
                .andExpect(jsonPath("$.data[0].messageCount").value(4));
    }

    @Test
    void history_returnsResultWrappedMessages() throws Exception {
        ChatMessageVO message = ChatMessageVO.builder().id(2L).sessionId("s1").role("assistant")
                .content("订单状态为待发货 [来源: tool=queryOrder]")
                .sources(Collections.singletonList(ChatSourceVO.builder().domain("tool").sourceId("queryOrder")
                        .docTitle("queryOrder").toolName("queryOrder").build()))
                .createTime(LocalDateTime.now()).build();
        when(chatSessionService.history(1L, "s1")).thenReturn(Collections.singletonList(message));

        mockMvc.perform(get("/user/chat/history").param("sessionId", "s1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(jsonPath("$.data[0].role").value("assistant"))
                .andExpect(jsonPath("$.data[0].sources[0].toolName").value("queryOrder"));
    }

    @Test
    void stream_delegatesToAgentService() throws Exception {
        SseEmitter emitter = new SseEmitter(1000L);
        when(chatAgentService.stream(org.mockito.ArgumentMatchers.eq(1L), org.mockito.ArgumentMatchers.any()))
                .thenReturn(emitter);

        mockMvc.perform(post("/user/chat/stream")
                        .contentType("application/json")
                        .content("{\"message\":\"你好\"}"))
                .andExpect(request().asyncStarted());
    }
}
