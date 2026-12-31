package com.sky.ai.chat;

import com.alibaba.fastjson.JSON;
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
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Service
@Slf4j
public class ChatSessionServiceImpl implements ChatSessionService {

    @Autowired
    private ChatSessionMapper chatSessionMapper;

    @Autowired
    private ChatMessageMapper chatMessageMapper;

    @Autowired
    private ChatMemoryService chatMemoryService;

    @Override
    public ChatSession getOrCreate(Long userId, String sessionId) {
        if (userId == null) {
            throw new ChatSessionNotFoundException("用户未登录");
        }
        if (!StringUtils.hasText(sessionId)) {
            LocalDateTime now = LocalDateTime.now();
            ChatSession session = ChatSession.builder()
                    .id(UUID.randomUUID().toString().replace("-", ""))
                    .userId(userId)
                    .title(ChatConstant.DEFAULT_TITLE)
                    .createTime(now)
                    .updateTime(now)
                    .lastMessageTime(now)
                    .build();
            chatSessionMapper.insert(session);
            log.info("新建对话会话：sessionId={}, userId={}", session.getId(), userId);
            return session;
        }
        ChatSession session = chatSessionMapper.getById(sessionId.trim());
        if (session == null || !userId.equals(session.getUserId())) {
            throw new ChatSessionNotFoundException("会话不存在或无权访问");
        }
        return session;
    }

    @Override
    public List<ChatTurn> recentTurns(String sessionId) {
        if (!StringUtils.hasText(sessionId)) {
            return new ArrayList<>();
        }
        return chatMemoryService.getRecent(sessionId);
    }

    @Override
    public void appendUserMessage(ChatSession session, String content) {
        LocalDateTime now = LocalDateTime.now();
        chatMessageMapper.insert(ChatMessage.builder()
                .sessionId(session.getId())
                .role("user")
                .content(content)
                .createTime(now)
                .build());
        ChatSession update = ChatSession.builder()
                .id(session.getId())
                .updateTime(now)
                .lastMessageTime(now)
                .build();
        String currentTitle = session.getTitle();
        if (!StringUtils.hasText(currentTitle) || ChatConstant.DEFAULT_TITLE.equals(currentTitle)) {
            String title = buildTitle(content);
            update.setTitle(title);
            session.setTitle(title);
        }
        chatSessionMapper.update(update);
        chatMemoryService.appendTurn(session.getId(), "user", content);
    }

    @Override
    public void appendAssistantMessage(String sessionId, String content, List<ChatSourceVO> sources) {
        LocalDateTime now = LocalDateTime.now();
        List<ChatSourceVO> safeSources = sources == null ? Collections.emptyList() : sources;
        chatMessageMapper.insert(ChatMessage.builder()
                .sessionId(sessionId)
                .role("assistant")
                .content(content)
                .sourcesJson(JSON.toJSONString(safeSources))
                .createTime(now)
                .build());
        chatSessionMapper.update(ChatSession.builder()
                .id(sessionId)
                .updateTime(now)
                .lastMessageTime(now)
                .build());
        chatMemoryService.appendTurn(sessionId, "assistant", content);
    }

    @Override
    public List<ChatMessageVO> history(Long userId, String sessionId) {
        if (!StringUtils.hasText(sessionId)) {
            throw new ChatBusinessException("sessionId 不能为空");
        }
        ChatSession session = chatSessionMapper.getById(sessionId.trim());
        if (session == null || !userId.equals(session.getUserId())) {
            throw new ChatSessionNotFoundException("会话不存在或无权访问");
        }
        List<ChatMessage> messages = chatMessageMapper.listBySessionId(sessionId.trim(), 200);
        List<ChatMessageVO> result = new ArrayList<>();
        if (CollectionUtils.isEmpty(messages)) {
            return result;
        }
        for (ChatMessage message : messages) {
            if (!"user".equals(message.getRole()) && !"assistant".equals(message.getRole())) {
                continue;
            }
            List<ChatSourceVO> sources = parseSources(message.getSourcesJson());
            result.add(ChatMessageVO.builder()
                    .id(message.getId())
                    .sessionId(message.getSessionId())
                    .role(message.getRole())
                    .content(message.getContent())
                    .toolName(message.getToolName())
                    .sources(sources)
                    .createTime(message.getCreateTime())
                    .build());
        }
        return result;
    }

    @Override
    public List<ChatSessionVO> listSessions(Long userId) {
        List<ChatSessionVO> sessions = chatSessionMapper.listByUserId(userId, 20);
        return sessions == null ? new ArrayList<>() : sessions;
    }

    private List<ChatSourceVO> parseSources(String json) {
        if (!StringUtils.hasText(json)) {
            return new ArrayList<>();
        }
        try {
            List<ChatSourceVO> list = JSON.parseArray(json, ChatSourceVO.class);
            return list == null ? new ArrayList<>() : list;
        } catch (Exception e) {
            log.warn("解析消息来源失败：{}", e.getMessage());
            return new ArrayList<>();
        }
    }

    private String buildTitle(String content) {
        String normalized = content == null ? "" : content.replaceAll("\\s+", " ").trim();
        if (normalized.length() <= 20) {
            return StringUtils.hasText(normalized) ? normalized : ChatConstant.DEFAULT_TITLE;
        }
        return normalized.substring(0, 20) + "…";
    }
}
