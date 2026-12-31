package com.sky.service.impl;

import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import com.sky.constant.ProductStatusConstant;
import com.sky.constant.ProductTypeConstant;
import com.sky.constant.RetrievalDomainConstant;
import com.sky.entity.KnowledgeChunk;
import com.sky.entity.KnowledgeDocument;
import com.sky.entity.Product;
import com.sky.entity.ProductSku;
import com.sky.exception.AiServiceException;
import com.sky.exception.RetrievalBusinessException;
import com.sky.mapper.KnowledgeChunkMapper;
import com.sky.mapper.KnowledgeDocumentMapper;
import com.sky.mapper.ProductMapper;
import com.sky.mapper.ProductSkuMapper;
import com.sky.rag.chunk.DocumentChunker;
import com.sky.rag.embedding.EmbeddingClient;
import com.sky.rag.embedding.VectorCodec;
import com.sky.rag.retrieval.TextTokenizer;
import com.sky.rag.vector.VectorStore;
import com.sky.result.PageResult;
import com.sky.service.KnowledgeIndexService;
import com.sky.vo.KnowledgeDocumentVO;
import com.sky.vo.KnowledgeImportVO;
import com.sky.vo.ProductVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
@Slf4j
public class KnowledgeIndexServiceImpl implements KnowledgeIndexService {

    private static final String SOURCE_TYPE_RULE = "rule_file";
    private static final String SOURCE_TYPE_PRODUCT = "product_sku";

    @Autowired
    private KnowledgeDocumentMapper knowledgeDocumentMapper;

    @Autowired
    private KnowledgeChunkMapper knowledgeChunkMapper;

    @Autowired
    private ProductMapper productMapper;

    @Autowired
    private ProductSkuMapper productSkuMapper;

    @Autowired
    private DocumentChunker documentChunker;

    @Autowired
    private EmbeddingClient embeddingClient;

    @Autowired
    private TextTokenizer textTokenizer;

    @Autowired
    private VectorStore vectorStore;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public KnowledgeImportVO importRule(String title, String filename, String content) {
        if (StringUtils.hasText(filename)) {
            String lower = filename.toLowerCase(Locale.ROOT);
            if (!lower.endsWith(".md") && !lower.endsWith(".txt")) {
                throw new RetrievalBusinessException("仅支持导入 markdown(.md) 或纯文本(.txt) 规则文档");
            }
        }
        if (!StringUtils.hasText(content)) {
            throw new RetrievalBusinessException("规则文档内容不能为空");
        }
        String resolvedTitle = resolveTitle(title, filename, content);
        List<String> chunks = documentChunker.chunkRule(resolvedTitle, content);
        if (chunks.isEmpty()) {
            throw new RetrievalBusinessException("规则文档切分结果为空");
        }
        List<float[]> vectors = embedAll(chunks);

        LocalDateTime now = LocalDateTime.now();
        KnowledgeDocument document = KnowledgeDocument.builder()
                .title(resolvedTitle)
                .domain(RetrievalDomainConstant.RULE)
                .sourceType(SOURCE_TYPE_RULE)
                .sourceId(null)
                .content(content.trim())
                .status(1)
                .createTime(now)
                .updateTime(now)
                .build();
        knowledgeDocumentMapper.insert(document);

        List<KnowledgeChunk> chunkRows = buildChunkRows(document.getId(), RetrievalDomainConstant.RULE,
                String.valueOf(document.getId()), resolvedTitle, chunks, vectors, now);
        knowledgeChunkMapper.insertBatch(chunkRows);
        vectorStore.reload();
        log.info("规则文档导入成功：id={}, title={}, chunks={}", document.getId(), resolvedTitle, chunks.size());
        return KnowledgeImportVO.builder()
                .documentId(document.getId())
                .title(resolvedTitle)
                .chunkCount(chunks.size())
                .build();
    }

    @Override
    public PageResult page(String domain, String keyword, int page, int pageSize) {
        PageHelper.startPage(page <= 0 ? 1 : page, pageSize <= 0 ? 10 : pageSize);
        Page<KnowledgeDocumentVO> result = knowledgeDocumentMapper.pageQuery(domain, keyword);
        return new PageResult(result.getTotal(), new ArrayList<>(result.getResult()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteDocument(Long id) {
        if (id == null) {
            throw new RetrievalBusinessException("文档 id 不能为空");
        }
        KnowledgeDocument document = knowledgeDocumentMapper.getById(id);
        if (document == null) {
            throw new RetrievalBusinessException("知识文档不存在");
        }
        knowledgeChunkMapper.deleteByDocumentId(id);
        knowledgeDocumentMapper.deleteById(id);
        vectorStore.reload();
        log.info("知识文档已删除：id={}, title={}", id, document.getTitle());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rebuildAll() {
        rebuildAllProductsInternal();
        rebuildRulesInternal();
        vectorStore.reload();
        log.info("知识库全量重建完成");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rebuildAllProducts() {
        rebuildAllProductsInternal();
        vectorStore.reload();
    }

    private void rebuildAllProductsInternal() {
        List<KnowledgeDocument> existing = knowledgeDocumentMapper.listByDomain(RetrievalDomainConstant.PRODUCT);
        deleteDocumentsAndChunks(existing);

        List<PendingDoc> pendingDocs = new ArrayList<>();
        List<ProductVO> products = new ArrayList<>();
        products.addAll(productMapper.listOnSale(null, ProductTypeConstant.NORMAL));
        products.addAll(productMapper.listOnSale(null, ProductTypeConstant.COMBO));
        for (ProductVO product : products) {
            if (product == null || !ProductStatusConstant.ON_SALE.equals(product.getStatus())) {
                continue;
            }
            List<ProductSku> activeSkus = productSkuMapper.listBySpuId(product.getSpuId(), ProductStatusConstant.ON_SALE);
            if (CollectionUtils.isEmpty(activeSkus)) {
                continue;
            }
            for (ProductSku sku : activeSkus) {
                pendingDocs.add(buildProductPendingDoc(product, sku));
            }
        }
        indexPendingDocs(pendingDocs);
        log.info("商品知识库重建：products={}, skuDocs={}", products.size(), pendingDocs.size());
    }

    private void rebuildRulesInternal() {
        List<KnowledgeDocument> ruleDocs = knowledgeDocumentMapper.listByDomain(RetrievalDomainConstant.RULE);
        LocalDateTime now = LocalDateTime.now();
        for (KnowledgeDocument doc : ruleDocs) {
            knowledgeChunkMapper.deleteByDocumentId(doc.getId());
            List<String> chunks = documentChunker.chunkRule(doc.getTitle(), doc.getContent());
            if (chunks.isEmpty()) {
                continue;
            }
            List<float[]> vectors = embedAll(chunks);
            List<KnowledgeChunk> rows = buildChunkRows(doc.getId(), RetrievalDomainConstant.RULE,
                    String.valueOf(doc.getId()), doc.getTitle(), chunks, vectors, now);
            knowledgeChunkMapper.insertBatch(rows);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reindexProduct(Long spuId) {
        if (spuId == null) {
            return;
        }
        List<ProductSku> allSkus = productSkuMapper.listBySpuId(spuId, null);
        if (!CollectionUtils.isEmpty(allSkus)) {
            List<String> sourceIds = allSkus.stream().map(sku -> String.valueOf(sku.getSkuId())).collect(Collectors.toList());
            deleteDocsBySourceIds(RetrievalDomainConstant.PRODUCT, SOURCE_TYPE_PRODUCT, sourceIds);
        }
        Product product = productMapper.getById(spuId);
        if (product != null && ProductStatusConstant.ON_SALE.equals(product.getStatus())) {
            List<ProductSku> activeSkus = allSkus.stream()
                    .filter(sku -> ProductStatusConstant.ON_SALE.equals(sku.getStatus()))
                    .collect(Collectors.toList());
            if (!activeSkus.isEmpty()) {
                ProductVO productVO = productMapper.getVOById(spuId);
                if (productVO == null) {
                    productVO = new ProductVO();
                    productVO.setSpuId(product.getSpuId());
                    productVO.setName(product.getName());
                    productVO.setSellingPoint(product.getSellingPoint());
                    productVO.setDescription(product.getDescription());
                }
                List<PendingDoc> docs = new ArrayList<>();
                for (ProductSku sku : activeSkus) {
                    docs.add(buildProductPendingDoc(productVO, sku));
                }
                indexPendingDocs(docs);
            }
        }
        vectorStore.reload();
        log.info("商品知识库刷新：spuId={}", spuId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeSkuDocs(List<Long> skuIds) {
        if (CollectionUtils.isEmpty(skuIds)) {
            return;
        }
        List<String> sourceIds = skuIds.stream().map(String::valueOf).collect(Collectors.toList());
        deleteDocsBySourceIds(RetrievalDomainConstant.PRODUCT, SOURCE_TYPE_PRODUCT, sourceIds);
        vectorStore.reload();
        log.info("已移除 SKU 知识文档：skuIds={}", skuIds);
    }

    @Override
    public int countByDomain(String domain) {
        Integer count = knowledgeDocumentMapper.countByDomain(domain);
        return count == null ? 0 : count;
    }

    private void deleteDocsBySourceIds(String domain, String sourceType, List<String> sourceIds) {
        if (CollectionUtils.isEmpty(sourceIds)) {
            return;
        }
        List<Long> ids = knowledgeDocumentMapper.listIdsBySourceIds(domain, sourceType, sourceIds);
        if (!CollectionUtils.isEmpty(ids)) {
            knowledgeChunkMapper.deleteByDocumentIds(ids);
            knowledgeDocumentMapper.deleteByIds(ids);
        }
    }

    private void deleteDocumentsAndChunks(List<KnowledgeDocument> documents) {
        if (CollectionUtils.isEmpty(documents)) {
            return;
        }
        List<Long> ids = documents.stream().map(KnowledgeDocument::getId).collect(Collectors.toList());
        knowledgeChunkMapper.deleteByDocumentIds(ids);
        knowledgeDocumentMapper.deleteByIds(ids);
    }

    private PendingDoc buildProductPendingDoc(ProductVO product, ProductSku sku) {
        String content = buildProductContent(product, sku);
        List<String> chunks = documentChunker.chunkProduct(content);
        if (chunks.isEmpty()) {
            chunks = Collections.singletonList(content);
        }
        PendingDoc doc = new PendingDoc();
        doc.title = product.getName();
        doc.sourceId = String.valueOf(sku.getSkuId());
        doc.content = content;
        doc.chunks = new ArrayList<>();
        for (int i = 0; i < chunks.size(); i++) {
            PendingChunk pc = new PendingChunk();
            pc.index = i;
            pc.content = chunks.get(i);
            doc.chunks.add(pc);
        }
        return doc;
    }

    private String buildProductContent(ProductVO product, ProductSku sku) {
        String productName = buildProductDisplayName(product.getName(), sku.getName());
        StringBuilder sb = new StringBuilder();
        sb.append("商品名称：").append(productName).append('\n');
        sb.append("SKU编号：").append(sku.getSkuId()).append('\n');
        if (StringUtils.hasText(product.getCategoryName())) {
            sb.append("商品分类：").append(product.getCategoryName()).append('\n');
        }
        sb.append("价格：").append(sku.getPrice()).append("元\n");
        sb.append("规格：").append(StringUtils.hasText(sku.getSpecJson()) ? sku.getSpecJson() : "{}").append('\n');
        if (StringUtils.hasText(product.getSellingPoint())) {
            sb.append("商品卖点：").append(product.getSellingPoint()).append('\n');
        }
        if (StringUtils.hasText(product.getDescription())) {
            sb.append("商品描述：").append(product.getDescription());
        }
        return sb.toString().trim();
    }

    private String buildProductDisplayName(String productName, String skuName) {
        if (!StringUtils.hasText(skuName) || skuName.equals(productName)) {
            return productName;
        }
        if (skuName.startsWith(productName)) {
            return skuName;
        }
        return productName + " " + skuName;
    }

    private void indexPendingDocs(List<PendingDoc> pendingDocs) {
        if (CollectionUtils.isEmpty(pendingDocs)) {
            return;
        }
        List<String> allChunkTexts = new ArrayList<>();
        for (PendingDoc doc : pendingDocs) {
            for (PendingChunk chunk : doc.chunks) {
                allChunkTexts.add(chunk.content);
            }
        }
        List<float[]> vectors = embedAll(allChunkTexts);
        int vectorCursor = 0;
        LocalDateTime now = LocalDateTime.now();
        String model = embeddingClient.modelName();
        for (PendingDoc doc : pendingDocs) {
            KnowledgeDocument document = KnowledgeDocument.builder()
                    .title(doc.title)
                    .domain(RetrievalDomainConstant.PRODUCT)
                    .sourceType(SOURCE_TYPE_PRODUCT)
                    .sourceId(doc.sourceId)
                    .content(doc.content)
                    .status(1)
                    .createTime(now)
                    .updateTime(now)
                    .build();
            knowledgeDocumentMapper.insert(document);

            List<KnowledgeChunk> chunkRows = new ArrayList<>();
            for (PendingChunk chunk : doc.chunks) {
                float[] vector = vectors.get(vectorCursor++);
                chunkRows.add(KnowledgeChunk.builder()
                        .documentId(document.getId())
                        .domain(RetrievalDomainConstant.PRODUCT)
                        .sourceId(doc.sourceId)
                        .docTitle(doc.title)
                        .chunkIndex(chunk.index)
                        .content(chunk.content)
                        .tokenCount(textTokenizer.tokenize(chunk.content).size())
                        .embedding(VectorCodec.encode(vector))
                        .embeddingModel(model)
                        .embeddingDim(vector.length)
                        .createTime(now)
                        .updateTime(now)
                        .build());
            }
            knowledgeChunkMapper.insertBatch(chunkRows);
        }
    }

    private List<KnowledgeChunk> buildChunkRows(Long documentId, String domain, String sourceId, String docTitle,
                                                List<String> chunks, List<float[]> vectors, LocalDateTime now) {
        String model = embeddingClient.modelName();
        List<KnowledgeChunk> rows = new ArrayList<>();
        for (int i = 0; i < chunks.size(); i++) {
            String content = chunks.get(i);
            float[] vector = vectors.get(i);
            rows.add(KnowledgeChunk.builder()
                    .documentId(documentId)
                    .domain(domain)
                    .sourceId(sourceId)
                    .docTitle(docTitle)
                    .chunkIndex(i)
                    .content(content)
                    .tokenCount(textTokenizer.tokenize(content).size())
                    .embedding(VectorCodec.encode(vector))
                    .embeddingModel(model)
                    .embeddingDim(vector.length)
                    .createTime(now)
                    .updateTime(now)
                    .build());
        }
        return rows;
    }

    private List<float[]> embedAll(List<String> texts) {
        List<float[]> vectors = embeddingClient.embedBatch(texts);
        if (vectors == null || vectors.size() != texts.size()) {
            throw new AiServiceException("Embedding 返回数量与片段数量不一致");
        }
        for (float[] vector : vectors) {
            if (vector == null || vector.length == 0) {
                throw new AiServiceException("Embedding 返回了空向量");
            }
        }
        return vectors;
    }

    private String resolveTitle(String title, String filename, String content) {
        if (StringUtils.hasText(title)) {
            return title.trim();
        }
        if (StringUtils.hasText(filename)) {
            int dot = filename.lastIndexOf('.');
            String base = dot > 0 ? filename.substring(0, dot) : filename;
            if (StringUtils.hasText(base)) {
                return base.trim();
            }
        }
        for (String line : content.split("\\r?\\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("#")) {
                String heading = trimmed.replaceFirst("^#+\\s*", "").trim();
                if (StringUtils.hasText(heading)) {
                    return heading;
                }
            }
        }
        return "未命名规则文档";
    }

    private static class PendingDoc {
        private String title;
        private String sourceId;
        private String content;
        private List<PendingChunk> chunks;
    }

    private static class PendingChunk {
        private int index;
        private String content;
    }
}
