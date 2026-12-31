package com.sky.ai.chat;

import com.sky.ai.memory.ChatMemoryService;
import com.sky.ai.memory.ChatTurn;
import com.sky.constant.ChatConstant;
import com.sky.entity.ChatMessage;
import com.sky.entity.ChatSession;
import com.sky.exception.ChatBusinessException;
import com.sky.exception.ChatSessionNotFoundException;
import com.sky.mapper.ChatMessageMapper;
import com.sky.mapper.ChatSessionMapper;
import com.sky.vo.ChatMessageVO;
import com.sky.vo.ChatSessionVO;
import com.sky.vo.ChatSourceVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatSessionServiceImplTest {

    @Mock
    private ChatSessionMapper chatSessionMapper;
    @Mock
    private ChatMessageMapper chatMessageMapper;
    @Mock
    private ChatMemoryService chatMemoryService;

    @InjectMocks
    private ChatSessionServiceImpl chatSessionService;

    @Test
    void getOrCreate_blankSessionId_createsNewSession() {
        ChatSession session = chatSessionService.getOrCreate(1L, null);

        assertThat(session.getId()).isNotBlank();
        assertThat(session.getUserId()).isEqualTo(1L);
        assertThat(session.getTitle()).isEqualTo(ChatConstant.DEFAULT_TITLE);
        verify(chatSessionMapper).insert(session);
    }

    @Test
    void getOrCreate_otherUsersSession_throwsNotFound() {
        when(chatSessionMapper.getById("s1")).thenReturn(ChatSession.builder().id("s1").userId(2L).build());
        assertThatThrownBy(() -> chatSessionService.getOrCreate(1L, "s1"))
                .isInstanceOf(ChatSessionNotFoundException.class)
                .hasMessageContaining("无权访问");
    }

    @Test
    void appendUserMessage_persistsUpdatesTitleAndMemory() {
        ChatSession session = ChatSession.builder().id("s1").userId(1L).title(ChatConstant.DEFAULT_TITLE).build();

        chatSessionService.appendUserMessage(session, "帮我查一下订单 20250101001 的状态");

        ArgumentCaptor<ChatMessage> msgCaptor = ArgumentCaptor.forClass(ChatMessage.class);
        verify(chatMessageMapper).insert(msgCaptor.capture());
        assertThat(msgCaptor.getValue().getRole()).isEqualTo("user");
        assertThat(msgCaptor.getValue().getSessionId()).isEqualTo("s1");
        assertThat(msgCaptor.getValue().getContent()).contains("20250101001");

        ArgumentCaptor<ChatSession> sessionCaptor = ArgumentCaptor.forClass(ChatSession.class);
        verify(chatSessionMapper).update(sessionCaptor.capture());
        assertThat(sessionCaptor.getValue().getTitle()).isNotBlank();
        assertThat(session.getTitle()).isNotEqualTo(ChatConstant.DEFAULT_TITLE);
        verify(chatMemoryService).appendTurn("s1", "user", "帮我查一下订单 20250101001 的状态");
    }

    @Test
    void appendAssistantMessage_persistsSourcesJsonAndMemory() {
        List<ChatSourceVO> sources = Collections.singletonList(ChatSourceVO.builder()
                .domain("product").sourceId("1001").docTitle("敏感肌修护保湿面霜").chunkIndex(0).build());

        chatSessionService.appendAssistantMessage("s1", "回答内容 [来源: skuId=1001]", sources);

        ArgumentCaptor<ChatMessage> captor = ArgumentCaptor.forClass(ChatMessage.class);
        verify(chatMessageMapper).insert(captor.capture());
        assertThat(captor.getValue().getRole()).isEqualTo("assistant");
        assertThat(captor.getValue().getSourcesJson()).contains("1001").contains("敏感肌修护保湿面霜");
        verify(chatMemoryService).appendTurn("s1", "assistant", "回答内容 [来源: skuId=1001]");
    }

    @Test
    void history_returnsMessagesWithParsedSourcesAndValidatesOwner() {
        when(chatSessionMapper.getById("s1")).thenReturn(ChatSession.builder().id("s1").userId(1L).build());
        when(chatMessageMapper.listBySessionId("s1", 200)).thenReturn(Arrays.asList(
                ChatMessage.builder().id(1L).sessionId("s1").role("user").content("问题").createTime(LocalDateTime.now()).build(),
                ChatMessage.builder().id(2L).sessionId("s1").role("assistant").content("回答")
                        .sourcesJson("[{\"domain\":\"rule\",\"sourceId\":\"1\",\"docTitle\":\"退换货政策\",\"chunkIndex\":1}]")
                        .createTime(LocalDateTime.now()).build(),
                ChatMessage.builder().id(3L).sessionId("s1").role("tool").content("ignored").build()));

        List<ChatMessageVO> history = chatSessionService.history(1L, "s1");

        assertThat(history).hasSize(2);
        assertThat(history.get(0).getRole()).isEqualTo("user");
        assertThat(history.get(1).getSources()).hasSize(1);
        assertThat(history.get(1).getSources().get(0).getDocTitle()).isEqualTo("退换货政策");

        assertThatThrownBy(() -> chatSessionService.history(2L, "s1"))
                .isInstanceOf(ChatSessionNotFoundException.class);
    }

    @Test
    void listSessions_returnsRecentSessionsForUser() {
        LocalDateTime now = LocalDateTime.now();
        ChatSessionVO session = ChatSessionVO.builder().id("s9").title("查订单").messageCount(2)
                .lastMessageTime(now).createTime(now).build();
        when(chatSessionMapper.listByUserId(1L, 20)).thenReturn(Collections.singletonList(session));

        List<ChatSessionVO> sessions = chatSessionService.listSessions(1L);

        assertThat(sessions).hasSize(1);
        assertThat(sessions.get(0).getTitle()).isEqualTo("查订单");
        assertThat(sessions.get(0).getMessageCount()).isEqualTo(2);
    }

    @Test
    void history_blankSessionIdThrowsBusinessException() {
        assertThatThrownBy(() -> chatSessionService.history(1L, " "))
                .isInstanceOf(ChatBusinessException.class).hasMessageContaining("sessionId");
        verify(chatMessageMapper, never()).insert(any());
    }
}
