package com.sky.mapper;

import com.sky.entity.ChatSession;
import com.sky.vo.ChatSessionVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ChatSessionMapper {

    void insert(ChatSession session);

    ChatSession getById(@Param("id") String id);

    void update(ChatSession session);

    /**
     * 查询某用户最近的会话（按最后消息时间倒序）
     */
    List<ChatSessionVO> listByUserId(@Param("userId") Long userId, @Param("limit") Integer limit);
}
