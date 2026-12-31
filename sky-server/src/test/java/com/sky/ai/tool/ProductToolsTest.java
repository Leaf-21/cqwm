package com.sky.ai.tool;

import com.sky.service.ProductService;
import com.sky.vo.ProductSkuVO;
import com.sky.vo.ProductVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductToolsTest {

    @Mock
    private ProductService productService;

    @InjectMocks
    private ProductTools productTools;

    private ProductVO product(long spuId, long skuId, String name) {
        ProductVO vo = new ProductVO();
        vo.setSpuId(spuId);
        vo.setName(name);
        vo.setPrice(new BigDecimal("59.00"));
        vo.setSellingPoint("冷萃锁鲜");
        vo.setDescription("精品挂耳咖啡");
        ProductSkuVO sku = new ProductSkuVO();
        sku.setSkuId(skuId);
        sku.setSpuId(spuId);
        sku.setName(name + " 10包");
        sku.setSpecJson("{\"规格\":\"10包\"}");
        sku.setPrice(new BigDecimal("59.00"));
        sku.setStock(180);
        sku.setStatus(1);
        vo.setSkus(Collections.singletonList(sku));
        return vo;
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchProductByKeyword_returnsRealSkusFromService() {
        when(productService.searchOnSale("咖啡", null)).thenReturn(Collections.singletonList(product(5L, 1008L, "冷萃精品挂耳咖啡")));

        Map<String, Object> result = productTools.searchProductByKeyword("咖啡", null);

        assertThat(result.get("success")).isEqualTo(true);
        assertThat(result.get("count")).isEqualTo(1);
        List<Map<String, Object>> products = (List<Map<String, Object>>) result.get("products");
        Map<String, Object> first = products.get(0);
        assertThat(first.get("spuId")).isEqualTo(5L);
        assertThat(first.get("name")).isEqualTo("冷萃精品挂耳咖啡");
        List<Map<String, Object>> skus = (List<Map<String, Object>>) first.get("skus");
        assertThat(skus.get(0)).containsEntry("skuId", 1008L).containsEntry("stock", 180);
    }

    @Test
    void searchProductByKeyword_limitsToTenAndHandlesEmpty() {
        List<ProductVO> twelve = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            twelve.add(product(i, 1000 + i, "商品" + i));
        }
        when(productService.searchOnSale("商品", 1L)).thenReturn(twelve);
        Map<String, Object> result = productTools.searchProductByKeyword("商品", 1L);
        assertThat(result.get("count")).isEqualTo(10);

        when(productService.searchOnSale("不存在", null)).thenReturn(Collections.emptyList());
        Map<String, Object> empty = productTools.searchProductByKeyword("不存在", null);
        assertThat(empty.get("success")).isEqualTo(true);
        assertThat(empty.get("count")).isEqualTo(0);
        assertThat(String.valueOf(empty.get("message"))).contains("未找到");
    }
}
