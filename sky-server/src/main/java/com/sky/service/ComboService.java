package com.sky.service;

import com.sky.dto.ComboDTO;
import com.sky.dto.ComboPageQueryDTO;
import com.sky.result.PageResult;
import com.sky.vo.ComboItemVO;
import com.sky.vo.ComboVO;

import java.util.List;

public interface ComboService {

    /**
     * 新增组合套餐（含默认 SKU 与组合明细），返回 spuId
     */
    Long save(ComboDTO comboDTO);

    /**
     * 组合套餐分页查询
     */
    PageResult pageQuery(ComboPageQueryDTO comboPageQueryDTO);

    /**
     * 批量删除组合套餐（仅允许下架且未被订单引用的套餐）
     */
    void deleteBatch(List<Long> spuIds);

    /**
     * 根据 spuId 查询组合套餐详情
     */
    ComboVO getById(Long spuId);

    /**
     * 修改组合套餐
     */
    void update(ComboDTO comboDTO);

    /**
     * 组合套餐上下架
     */
    void startOrStop(Integer status, Long spuId);

    /**
     * 用户端上架组合套餐列表
     */
    List<ComboVO> listForUser(Long categoryId);

    /**
     * 用户端组合套餐明细
     */
    List<ComboItemVO> itemsForUser(Long spuId);
}
