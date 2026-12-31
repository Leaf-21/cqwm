package com.sky.mapper;

import com.github.pagehelper.Page;
import com.sky.dto.ComboPageQueryDTO;
import com.sky.entity.ComboItem;
import com.sky.vo.ComboItemVO;
import com.sky.vo.ComboVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ComboMapper {

    /**
     * 管理端组合套餐分页
     */
    Page<ComboVO> pageQuery(ComboPageQueryDTO comboPageQueryDTO);

    /**
     * 组合套餐视图（含分类名与默认 SKU）
     */
    ComboVO getVOBySpuId(@Param("spuId") Long spuId);

    /**
     * 用户端上架组合套餐列表
     */
    List<ComboVO> listOnSale(@Param("categoryId") Long categoryId);

    /**
     * 查询组合明细实体
     */
    List<ComboItem> getItemsByComboSpuId(@Param("comboSpuId") Long comboSpuId);

    /**
     * 查询组合明细视图（关联 SKU、SPU）
     */
    List<ComboItemVO> getItemVOsByComboSpuId(@Param("comboSpuId") Long comboSpuId);

    /**
     * 批量插入组合明细
     */
    void insertItems(@Param("items") List<ComboItem> items);

    /**
     * 删除组合明细
     */
    void deleteItemsByComboSpuId(@Param("comboSpuId") Long comboSpuId);

    /**
     * 查询引用了指定 SKU 的组合套餐 SPU
     */
    List<Long> getComboSpuIdsBySkuId(@Param("skuId") Long skuId);

    /**
     * 查询引用了指定商品（任一 SKU）的组合套餐 SPU
     */
    List<Long> getComboSpuIdsBySpuId(@Param("spuId") Long spuId);

    /**
     * 统计引用某 SKU 的组合明细数
     */
    Integer countBySkuId(@Param("skuId") Long skuId);

    /**
     * 统计引用一组 SKU 的组合明细数
     */
    Integer countBySkuIds(@Param("skuIds") List<Long> skuIds);
}
