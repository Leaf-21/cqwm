package com.sky.mapper;

import com.sky.entity.User;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Map;

@Mapper
public interface UserMapper {

    /**
     * 根据id获取用户信息
     */
    User getById(Long id);

    /**
     * 根据openid获取当前用户
     */
    User getByOpenId(@Param("openid") String openid);

    /**
     * 创建新用户（createTime 由 Service 写入）
     */
    void insert(User user);

    /**
     * 根据动态条件统计用户数量
     */
    Integer countByMap(Map map);
}
