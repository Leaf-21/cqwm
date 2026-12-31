package com.sky.controller.admin;

import com.sky.constant.RetrievalDomainConstant;
import com.sky.exception.BaseException;
import com.sky.exception.RetrievalBusinessException;
import com.sky.rag.embedding.EmbeddingClient;
import com.sky.result.PageResult;
import com.sky.result.Result;
import com.sky.service.KnowledgeIndexService;
import com.sky.vo.KnowledgeImportVO;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 知识库管理（规则文档导入/删除/重建）
 */
@RestController
@RequestMapping("/admin/knowledge")
@Api(tags = "知识库管理接口")
@Slf4j
public class KnowledgeController {

    @Autowired
    private KnowledgeIndexService knowledgeIndexService;

    @Autowired
    private EmbeddingClient embeddingClient;

    @PostMapping("/import")
    @ApiOperation("导入 markdown/txt 规则文档并向量化")
    public Result<KnowledgeImportVO> importRule(@RequestParam("file") MultipartFile file,
                                                @RequestParam(value = "title", required = false) String title) {
        if (file == null || file.isEmpty()) {
            throw new BaseException("规则文档不能为空");
        }
        String filename = file.getOriginalFilename();
        String lower = filename == null ? "" : filename.toLowerCase();
        if (!lower.endsWith(".md") && !lower.endsWith(".txt")) {
            throw new RetrievalBusinessException("仅支持导入 markdown(.md) 或纯文本(.txt) 规则文档");
        }
        try {
            String content = new String(file.getBytes(), StandardCharsets.UTF_8);
            KnowledgeImportVO result = knowledgeIndexService.importRule(title, filename, content);
            log.info("规则文档导入：title={}, chunks={}", result.getTitle(), result.getChunkCount());
            return Result.success(result);
        } catch (RetrievalBusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BaseException("读取规则文档失败：" + e.getMessage());
        }
    }

    @GetMapping("/page")
    @ApiOperation("知识库文档分页")
    public Result<PageResult> page(@RequestParam(required = false) String domain,
                                   @RequestParam(required = false) String keyword,
                                   @RequestParam(defaultValue = "1") int page,
                                   @RequestParam(defaultValue = "10") int pageSize) {
        return Result.success(knowledgeIndexService.page(domain, keyword, page, pageSize));
    }

    @DeleteMapping("/{id}")
    @ApiOperation("删除知识库文档")
    public Result delete(@PathVariable Long id) {
        knowledgeIndexService.deleteDocument(id);
        return Result.success();
    }

    @PostMapping("/rebuild")
    @ApiOperation("全量重建商品与规则知识库索引")
    public Result<Map<String, Object>> rebuild() {
        log.info("开始全量重建知识库索引...");
        knowledgeIndexService.rebuildAll();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("ruleDocs", knowledgeIndexService.countByDomain(RetrievalDomainConstant.RULE));
        data.put("productDocs", knowledgeIndexService.countByDomain(RetrievalDomainConstant.PRODUCT));
        data.put("embeddingModel", embeddingClient.modelName());
        return Result.success(data);
    }
}
