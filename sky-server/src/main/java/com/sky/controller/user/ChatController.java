package com.sky.controller.user;

import com.sky.ai.chat.ChatAgentService;
import com.sky.ai.chat.ChatSessionService;
import com.sky.context.BaseContext;
import com.sky.dto.ChatRequest;
import com.sky.exception.UserNotLoginException;
import com.sky.result.Result;
import com.sky.vo.ChatMessageVO;
import com.sky.vo.ChatSessionVO;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

/**
 * C 端智能导购/客服对话
 */
@RestController
@RequestMapping("/user/chat")
@Api(tags = "C端-智能导购与客服")
@Slf4j
public class ChatController {

    @Autowired
    private ChatAgentService chatAgentService;

    @Autowired
    private ChatSessionService chatSessionService;

    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @ApiOperation("流式对话（SSE：session/sources/delta/done/error）")
    public SseEmitter stream(@RequestBody ChatRequest request) {
        Long userId = BaseContext.getCurrentId();
        if (userId == null) {
            throw new UserNotLoginException();
        }
        log.info("用户发起对话：userId={}, sessionId={}, retrievalEnabled={}", userId,
                request == null ? null : request.getSessionId(), request == null ? null : request.getRetrievalEnabled());
        return chatAgentService.stream(userId, request);
    }

    @GetMapping("/sessions")
    @ApiOperation("查询当前用户最近的历史会话列表")
    public Result<List<ChatSessionVO>> sessions() {
        Long userId = BaseContext.getCurrentId();
        if (userId == null) {
            throw new UserNotLoginException();
        }
        return Result.success(chatSessionService.listSessions(userId));
    }

    @GetMapping("/history")
    @ApiOperation("查询对话历史")
    public Result<List<ChatMessageVO>> history(@RequestParam("sessionId") String sessionId) {
        Long userId = BaseContext.getCurrentId();
        if (userId == null) {
            throw new UserNotLoginException();
        }
        return Result.success(chatSessionService.history(userId, sessionId));
    }
}
