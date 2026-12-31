package com.sky.rag.bootstrap;

import com.sky.constant.RetrievalDomainConstant;
import com.sky.properties.RagProperties;
import com.sky.rag.vector.VectorStore;
import com.sky.service.KnowledgeIndexService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * 知识库启动初始化：
 * 1) 规则文档为空时导入 classpath:knowledge/*.md
 * 2) 商品知识库为空时构建全部上架 SKU 文档
 * 3) 加载 MySQL 中持久化的向量到内存索引
 */
@Component
@Slf4j
public class KnowledgeBootstrap implements ApplicationRunner {

    private static final List<String> PREFERRED_ORDER = Arrays.asList("退换货政策", "物流说明", "优惠规则");

    @Autowired
    private RagProperties ragProperties;

    @Autowired
    private KnowledgeIndexService knowledgeIndexService;

    @Autowired
    private VectorStore vectorStore;

    @Override
    public void run(ApplicationArguments args) {
        try {
            vectorStore.reload();
            if (!ragProperties.isBootstrapEnabled()) {
                log.info("知识库自动初始化已关闭（sky.rag.bootstrap-enabled=false）");
                return;
            }
            long start = System.currentTimeMillis();
            int ruleDocs = knowledgeIndexService.countByDomain(RetrievalDomainConstant.RULE);
            if (ruleDocs == 0) {
                importDefaultRules();
            } else {
                log.info("规则知识库已存在 {} 篇文档，跳过默认规则导入", ruleDocs);
            }
            int productDocs = knowledgeIndexService.countByDomain(RetrievalDomainConstant.PRODUCT);
            if (productDocs == 0) {
                knowledgeIndexService.rebuildAllProducts();
            } else {
                log.info("商品知识库已存在 {} 篇文档，跳过重建", productDocs);
            }
            vectorStore.reload();
            log.info("知识库初始化完成：ruleDocs={}, productDocs={}, vectorSize(rule)={}, vectorSize(product)={}, elapsed={}ms",
                    knowledgeIndexService.countByDomain(RetrievalDomainConstant.RULE),
                    knowledgeIndexService.countByDomain(RetrievalDomainConstant.PRODUCT),
                    vectorStore.size(RetrievalDomainConstant.RULE),
                    vectorStore.size(RetrievalDomainConstant.PRODUCT),
                    System.currentTimeMillis() - start);
        } catch (Exception e) {
            log.error("知识库初始化失败（服务继续启动，可调用 POST /admin/knowledge/rebuild 重试）：{}", e.getMessage(), e);
        }
    }

    private void importDefaultRules() throws Exception {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        Resource[] resources = resolver.getResources("classpath:knowledge/*.md");
        List<Resource> sorted = new ArrayList<>(Arrays.asList(resources));
        sorted.sort(Comparator.comparingInt(this::orderOf).thenComparing(r -> r.getFilename() == null ? "" : r.getFilename()));
        for (Resource resource : sorted) {
            String filename = resource.getFilename();
            if (!StringUtils.hasText(filename)) {
                continue;
            }
            String title = filename.endsWith(".md") ? filename.substring(0, filename.length() - 3) : filename;
            String content = StreamUtils.copyToString(resource.getInputStream(), StandardCharsets.UTF_8);
            knowledgeIndexService.importRule(title, filename, content);
            log.info("默认规则文档已导入：{}", title);
        }
    }

    private int orderOf(Resource resource) {
        String filename = resource.getFilename() == null ? "" : resource.getFilename();
        int index = PREFERRED_ORDER.indexOf(filename.replace(".md", ""));
        return index < 0 ? Integer.MAX_VALUE : index;
    }
}
