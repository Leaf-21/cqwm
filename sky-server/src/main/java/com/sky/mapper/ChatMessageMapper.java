package com.sky.mapper;

import com.sky.entity.ChatMessage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ChatMessageMapper {

    void insert(ChatMessage message);

    /**
     * 查询会话最近 limit 条消息，按 id 升序返回
     */
    List<ChatMessage> listBySessionId(@Param("sessionId") String sessionId, @Param("limit") Integer limit);
}
