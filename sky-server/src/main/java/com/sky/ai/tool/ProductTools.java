package com.sky.ai.tool;

import com.sky.entity.ProductSku;
import com.sky.exception.BaseException;
import com.sky.service.ProductService;
import com.sky.vo.ProductSkuVO;
import com.sky.vo.ProductVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 商品结构化搜索工具（RAG 的补充）
 */
@Component
@Slf4j
public class ProductTools {

    private static final int MAX_PRODUCTS = 10;

    @Autowired
    private ProductService productService;

    @AiTool(name = "searchProductByKeyword",
            description = "按关键词结构化搜索上架商品，返回真实商品与 SKU 的 skuId、规格、价格、库存和卖点。"
                    + "当用户给出明确商品关键词或品类，或知识库片段不足以确认价格库存时作为 RAG 的补充调用；"
                    + "只能使用本工具返回的真实商品数据作答，并标注 [来源: skuId=xxx]，不得编造商品。")
    public Map<String, Object> searchProductByKeyword(
            @AiToolParam(name = "keyword", description = "商品关键词，例如 保湿面霜、咖啡、耳机") String keyword,
            @AiToolParam(name = "categoryId", description = "商品分类 ID，可为空", required = false) Long categoryId) {
        try {
            List<ProductVO> products = productService.searchOnSale(keyword, categoryId);
            if (products == null) {
                products = new ArrayList<>();
            }
            if (products.size() > MAX_PRODUCTS) {
                products = new ArrayList<>(products.subList(0, MAX_PRODUCTS));
            }
            List<Map<String, Object>> productItems = new ArrayList<>();
            for (ProductVO product : products) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("spuId", product.getSpuId());
                item.put("name", product.getName());
                item.put("price", product.getPrice());
                item.put("categoryId", product.getCategoryId());
                item.put("categoryName", product.getCategoryName());
                item.put("sellingPoint", product.getSellingPoint());
                item.put("description", product.getDescription());
                List<Map<String, Object>> skus = new ArrayList<>();
                if (!CollectionUtils.isEmpty(product.getSkus())) {
                    for (ProductSkuVO sku : product.getSkus()) {
                        Map<String, Object> skuItem = new LinkedHashMap<>();
                        skuItem.put("skuId", sku.getSkuId());
                        skuItem.put("name", sku.getName());
                        skuItem.put("specJson", sku.getSpecJson());
                        skuItem.put("price", sku.getPrice());
                        skuItem.put("stock", sku.getStock());
                        skuItem.put("status", sku.getStatus());
                        skus.add(skuItem);
                    }
                }
                item.put("skus", skus);
                productItems.add(item);
            }
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("success", true);
            result.put("keyword", keyword);
            result.put("count", productItems.size());
            result.put("products", productItems);
            if (productItems.isEmpty()) {
                result.put("message", "未找到匹配的上架商品，请如实告知用户，不要编造商品。");
            }
            log.info("searchProductByKeyword 工具执行成功：keyword={}, count={}", keyword, productItems.size());
            return result;
        } catch (BaseException e) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("success", false);
            result.put("message", e.getMessage());
            return result;
        }
    }
}
