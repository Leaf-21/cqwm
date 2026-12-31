package com.sky.controller.admin;

import com.sky.dto.ComboDTO;
import com.sky.dto.ComboPageQueryDTO;
import com.sky.result.PageResult;
import com.sky.result.Result;
import com.sky.service.ComboService;
import com.sky.vo.ComboVO;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Set;

/**
 * 组合套餐管理（参照 SetmealController 结构）
 */
@RestController
@RequestMapping("/admin/combo")
@Api(tags = "组合套餐管理接口")
@Slf4j
public class ComboController {

    @Autowired
    private ComboService comboService;

    @Autowired
    private RedisTemplate redisTemplate;

    @PostMapping
    @ApiOperation("新增组合套餐")
    public Result<Long> save(@RequestBody ComboDTO comboDTO) {
        log.info("新增组合套餐：{}", comboDTO);
        Long spuId = comboService.save(comboDTO);
        clearCache("combo_*");
        return Result.success(spuId);
    }

    @GetMapping("/page")
    @ApiOperation("组合套餐分页查询")
    public Result<PageResult> page(ComboPageQueryDTO comboPageQueryDTO) {
        return Result.success(comboService.pageQuery(comboPageQueryDTO));
    }

    @DeleteMapping
    @ApiOperation("批量删除组合套餐")
    public Result delete(@RequestParam List<Long> ids) {
        log.info("批量删除组合套餐：{}", ids);
        comboService.deleteBatch(ids);
        clearCache("combo_*");
        return Result.success();
    }

    @GetMapping("/{spuId}")
    @ApiOperation("根据 spuId 查询组合套餐")
    public Result<ComboVO> getById(@PathVariable Long spuId) {
        return Result.success(comboService.getById(spuId));
    }

    @PutMapping
    @ApiOperation("修改组合套餐")
    public Result update(@RequestBody ComboDTO comboDTO) {
        log.info("修改组合套餐：{}", comboDTO);
        comboService.update(comboDTO);
        clearCache("combo_*");
        return Result.success();
    }

    @PostMapping("/status/{status}")
    @ApiOperation("组合套餐上下架")
    public Result startOrStop(@PathVariable Integer status, @RequestParam Long spuId) {
        log.info("组合套餐上下架：spuId={}, status={}", spuId, status);
        comboService.startOrStop(status, spuId);
        clearCache("combo_*");
        return Result.success();
    }

    @GetMapping("/list")
    @ApiOperation("根据分类id查询上架组合套餐")
    public Result<List<ComboVO>> list(@RequestParam(required = false) Long categoryId) {
        return Result.success(comboService.listForUser(categoryId));
    }

    private void clearCache(String pattern) {
        try {
            Set keys = redisTemplate.keys(pattern);
            if (keys != null && !keys.isEmpty()) {
                redisTemplate.delete(keys);
            }
        } catch (Exception e) {
            log.warn("清理组合套餐缓存失败，已忽略：{}", e.getMessage());
        }
    }
}
