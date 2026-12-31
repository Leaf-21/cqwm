package com.sky.mapper;

import com.github.pagehelper.Page;
import com.sky.annotation.AutoFill;
import com.sky.dto.ProductPageQueryDTO;
import com.sky.entity.Product;
import com.sky.enumeration.OperationType;
import com.sky.vo.ProductVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.util.List;

@Mapper
public interface ProductMapper {

    /**
     * 新增商品 SPU
     */
    @AutoFill(OperationType.INSERT)
    void insert(Product product);

    /**
     * 修改商品 SPU
     */
    @AutoFill(OperationType.UPDATE)
    void update(Product product);

    /**
     * 管理端商品分页查询
     */
    Page<ProductVO> pageQuery(ProductPageQueryDTO productPageQueryDTO);

    /**
     * 根据 SPU id 查询商品视图
     */
    ProductVO getVOById(@Param("spuId") Long spuId);

    /**
     * 根据 SPU id 查询商品实体
     */
    Product getById(@Param("spuId") Long spuId);

    /**
     * 用户端上架商品列表（带分类名）
     */
    List<ProductVO> listOnSale(@Param("categoryId") Long categoryId, @Param("productType") Integer productType);

    /**
     * 用户端按关键词结构化搜索上架商品
     */
    List<ProductVO> searchOnSale(@Param("keyword") String keyword, @Param("categoryId") Long categoryId,
                                 @Param("productType") Integer productType);

    /**
     * 管理端按分类查询商品
     */
    List<Product> listByCategory(@Param("categoryId") Long categoryId, @Param("productType") Integer productType);

    /**
     * 删除商品 SPU
     */
    void deleteById(@Param("spuId") Long spuId);

    /**
     * 更新商品展示价
     */
    void updatePrice(@Param("spuId") Long spuId, @Param("price") BigDecimal price);

    /**
     * 分类下商品数量
     */
    Integer countByCategoryId(@Param("categoryId") Long categoryId);

    /**
     * 按类型与上下架状态统计数量
     */
    Integer countByStatusAndType(@Param("status") Integer status, @Param("productType") Integer productType);
}
