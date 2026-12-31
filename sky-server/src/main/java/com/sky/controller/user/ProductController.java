package com.sky.controller.user;

import com.sky.result.Result;
import com.sky.service.ProductService;
import com.sky.vo.ProductVO;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * C 端商品浏览
 */
@RestController("userProductController")
@RequestMapping("/user/product")
@Api(tags = "C端-商品浏览接口")
@Slf4j
public class ProductController {

    @Autowired
    private ProductService productService;

    @GetMapping("/list")
    @ApiOperation("根据分类id查询上架商品（含上架 SKU）")
    public Result<List<ProductVO>> list(@RequestParam(required = false) Long categoryId) {
        return Result.success(productService.listForUser(categoryId));
    }

    @GetMapping("/search")
    @ApiOperation("按关键词搜索上架商品")
    public Result<List<ProductVO>> search(@RequestParam(required = false) String keyword,
                                          @RequestParam(required = false) Long categoryId) {
        return Result.success(productService.searchOnSale(keyword, categoryId));
    }

    @GetMapping("/{spuId}")
    @ApiOperation("查询上架商品详情（含 SKU）")
    public Result<ProductVO> detail(@PathVariable Long spuId) {
        return Result.success(productService.getDetailForUser(spuId));
    }
}
