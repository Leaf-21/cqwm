package com.sky.controller.admin;

import com.sky.dto.ProductDTO;
import com.sky.dto.ProductPageQueryDTO;
import com.sky.dto.ProductSkuDTO;
import com.sky.result.PageResult;
import com.sky.result.Result;
import com.sky.service.ProductService;
import com.sky.vo.ProductVO;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Set;

/**
 * 商品管理（参照 DishController 结构，菜品改为商品 SPU/SKU）
 */
@RestController
@RequestMapping("/admin/product")
@Api(tags = "商品管理接口")
@Slf4j
public class ProductController {

    @Autowired
    private ProductService productService;

    @Autowired
    private RedisTemplate redisTemplate;

    @PostMapping
    @ApiOperation("新增商品")
    public Result<Long> save(@RequestBody ProductDTO productDTO) {
        log.info("新增商品：{}", productDTO);
        Long spuId = productService.save(productDTO);
        clearCache("product_*");
        return Result.success(spuId);
    }

    @GetMapping("/page")
    @ApiOperation("商品分页查询")
    public Result<PageResult> page(ProductPageQueryDTO productPageQueryDTO) {
        log.info("商品分页查询：{}", productPageQueryDTO);
        return Result.success(productService.pageQuery(productPageQueryDTO));
    }

    @DeleteMapping
    @ApiOperation("商品批量删除")
    public Result delete(@RequestParam List<Long> ids) {
        log.info("商品批量删除：{}", ids);
        productService.deleteBatch(ids);
        clearCache("product_*");
        return Result.success();
    }

    @GetMapping("/{spuId}")
    @ApiOperation("根据 spuId 查询商品")
    public Result<ProductVO> getById(@PathVariable Long spuId) {
        return Result.success(productService.getById(spuId));
    }

    @PutMapping
    @ApiOperation("修改商品")
    public Result update(@RequestBody ProductDTO productDTO) {
        log.info("修改商品：{}", productDTO);
        productService.update(productDTO);
        clearCache("product_*");
        return Result.success();
    }

    @GetMapping("/list")
    @ApiOperation("根据分类id查询上架商品")
    public Result<List<ProductVO>> list(@RequestParam(required = false) Long categoryId) {
        return Result.success(productService.list(categoryId));
    }

    @PostMapping("/status/{status}")
    @ApiOperation("商品上下架")
    public Result startOrStop(@PathVariable Integer status, @RequestParam Long spuId) {
        log.info("商品上下架：spuId={}, status={}", spuId, status);
        productService.startOrStop(status, spuId);
        clearCache("product_*");
        return Result.success();
    }

    @PostMapping("/sku")
    @ApiOperation("新增商品 SKU")
    public Result addSku(@RequestBody ProductSkuDTO productSkuDTO) {
        log.info("新增 SKU：{}", productSkuDTO);
        productService.addSku(productSkuDTO);
        clearCache("product_*");
        return Result.success();
    }

    @PutMapping("/sku")
    @ApiOperation("修改商品 SKU")
    public Result updateSku(@RequestBody ProductSkuDTO productSkuDTO) {
        log.info("修改 SKU：{}", productSkuDTO);
        productService.updateSku(productSkuDTO);
        clearCache("product_*");
        return Result.success();
    }

    @DeleteMapping("/sku/{skuId}")
    @ApiOperation("删除商品 SKU")
    public Result deleteSku(@PathVariable Long skuId) {
        log.info("删除 SKU：{}", skuId);
        productService.deleteSku(skuId);
        clearCache("product_*");
        return Result.success();
    }

    @PostMapping("/sku/status/{status}")
    @ApiOperation("SKU 上下架")
    public Result startOrStopSku(@PathVariable Integer status, @RequestParam Long skuId) {
        log.info("SKU 上下架：skuId={}, status={}", skuId, status);
        productService.startOrStopSku(status, skuId);
        clearCache("product_*");
        return Result.success();
    }

    /**
     * 清理商品缓存；Redis 不可用时仅记录告警，不影响商品写操作
     */
    private void clearCache(String pattern) {
        try {
            Set keys = redisTemplate.keys(pattern);
            if (keys != null && !keys.isEmpty()) {
                redisTemplate.delete(keys);
            }
        } catch (Exception e) {
            log.warn("清理商品缓存失败，已忽略：{}", e.getMessage());
        }
    }
}
