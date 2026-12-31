package com.sky.controller.user;

import com.sky.result.Result;
import com.sky.service.ComboService;
import com.sky.vo.ComboItemVO;
import com.sky.vo.ComboVO;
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
 * C 端组合套餐浏览
 */
@RestController("userComboController")
@RequestMapping("/user/combo")
@Api(tags = "C端-组合套餐浏览接口")
@Slf4j
public class ComboController {

    @Autowired
    private ComboService comboService;

    @GetMapping("/list")
    @ApiOperation("根据分类id查询上架组合套餐")
    public Result<List<ComboVO>> list(@RequestParam(required = false) Long categoryId) {
        return Result.success(comboService.listForUser(categoryId));
    }

    @GetMapping("/items/{spuId}")
    @ApiOperation("根据组合套餐 spuId 查询包含的商品明细")
    public Result<List<ComboItemVO>> items(@PathVariable Long spuId) {
        return Result.success(comboService.itemsForUser(spuId));
    }
}
