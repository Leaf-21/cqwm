package com.sky.service.impl;

import com.sky.context.BaseContext;
import com.sky.dto.ProductDTO;
import com.sky.dto.ProductSkuDTO;
import com.sky.entity.Product;
import com.sky.entity.ProductSku;
import com.sky.exception.ProductBusinessException;
import com.sky.mapper.ComboMapper;
import com.sky.mapper.OrderDetailMapper;
import com.sky.mapper.ProductMapper;
import com.sky.mapper.ProductSkuMapper;
import com.sky.mapper.ShoppingCartMapper;
import com.sky.vo.ProductVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductServiceImplTest {

    @Mock
    private ProductMapper productMapper;
    @Mock
    private ProductSkuMapper productSkuMapper;
    @Mock
    private ComboMapper comboMapper;
    @Mock
    private OrderDetailMapper orderDetailMapper;
    @Mock
    private ShoppingCartMapper shoppingCartMapper;

    @InjectMocks
    private ProductServiceImpl productService;

    @BeforeEach
    void setUp() {
        BaseContext.setCurrentId(1L);
    }

    @AfterEach
    void tearDown() {
        BaseContext.removeCurrentId();
    }

    @Test
    void save_withSkus_insertsProductAndSkuAndSyncsPrice() {
        ProductSkuDTO sku = new ProductSkuDTO();
        sku.setName("敏感肌修护保湿面霜 50ml");
        sku.setSpecJson("{\"规格\":\"50ml\"}");
        sku.setPrice(new BigDecimal("129.00"));
        sku.setStock(10);
        sku.setStatus(1);

        ProductDTO dto = new ProductDTO();
        dto.setName("敏感肌修护保湿面霜");
        dto.setCategoryId(1L);
        dto.setDescription("敏感肌保湿");
        dto.setSellingPoint("神经酰胺修护");
        dto.setStatus(1);
        dto.setSkus(Collections.singletonList(sku));

        doAnswer(invocation -> {
            Product p = invocation.getArgument(0);
            p.setSpuId(10L);
            return null;
        }).when(productMapper).insert(any(Product.class));
        when(productSkuMapper.minOnSalePrice(10L)).thenReturn(new BigDecimal("129.00"));

        Long spuId = productService.save(dto);

        assertThat(spuId).isEqualTo(10L);
        ArgumentCaptor<Product> productCaptor = ArgumentCaptor.forClass(Product.class);
        verify(productMapper).insert(productCaptor.capture());
        assertThat(productCaptor.getValue().getProductType()).isEqualTo(1);
        assertThat(productCaptor.getValue().getPrice()).isEqualByComparingTo("129.00");

        ArgumentCaptor<ProductSku> skuCaptor = ArgumentCaptor.forClass(ProductSku.class);
        verify(productSkuMapper).insert(skuCaptor.capture());
        assertThat(skuCaptor.getValue().getSpuId()).isEqualTo(10L);
        assertThat(skuCaptor.getValue().getStock()).isEqualTo(10);
        verify(productMapper).updatePrice(10L, new BigDecimal("129.00"));
    }

    @Test
    void save_withoutName_throwsBusinessException() {
        ProductDTO dto = new ProductDTO();
        dto.setCategoryId(1L);
        dto.setPrice(BigDecimal.ONE);

        assertThatThrownBy(() -> productService.save(dto))
                .isInstanceOf(ProductBusinessException.class)
                .hasMessageContaining("商品名称");
        verify(productMapper, never()).insert(any());
    }

    @Test
    void startOrStop_offShelf_cascadesToCombosContainingSku() {
        Product normal = Product.builder().spuId(1L).productType(1).status(1).build();
        Product combo = Product.builder().spuId(8L).productType(2).status(1).build();
        ProductSku comboSku = ProductSku.builder().skuId(2001L).spuId(8L).status(1).build();

        when(productMapper.getById(1L)).thenReturn(normal);
        when(comboMapper.getComboSpuIdsBySpuId(1L)).thenReturn(Collections.singletonList(8L));
        when(productMapper.getById(8L)).thenReturn(combo);
        when(productSkuMapper.listBySpuId(8L, null)).thenReturn(Collections.singletonList(comboSku));

        productService.startOrStop(0, 1L);

        ArgumentCaptor<Product> productCaptor = ArgumentCaptor.forClass(Product.class);
        verify(productMapper, times(2)).update(productCaptor.capture());
        assertThat(productCaptor.getAllValues()).extracting(Product::getSpuId)
                .containsExactly(1L, 8L);
        assertThat(productCaptor.getAllValues()).allMatch(p -> Integer.valueOf(0).equals(p.getStatus()));

        ArgumentCaptor<ProductSku> skuCaptor = ArgumentCaptor.forClass(ProductSku.class);
        verify(productSkuMapper).update(skuCaptor.capture());
        assertThat(skuCaptor.getValue().getSkuId()).isEqualTo(2001L);
        assertThat(skuCaptor.getValue().getStatus()).isEqualTo(0);
    }

    @Test
    void deleteBatch_onSaleProduct_throws() {
        when(productMapper.getById(1L)).thenReturn(
                Product.builder().spuId(1L).productType(1).status(1).build());

        assertThatThrownBy(() -> productService.deleteBatch(Collections.singletonList(1L)))
                .isInstanceOf(ProductBusinessException.class)
                .hasMessageContaining("上架");
        verify(productMapper, never()).deleteById(anyLong());
    }

    @Test
    void getDetailForUser_offShelf_throws() {
        when(productMapper.getById(1L)).thenReturn(
                Product.builder().spuId(1L).productType(1).status(0).build());

        assertThatThrownBy(() -> productService.getDetailForUser(1L))
                .isInstanceOf(ProductBusinessException.class)
                .hasMessageContaining("下架");
    }

    @Test
    void addSku_persistsSkuAndRefreshesMinPrice() {
        Product product = Product.builder().spuId(1L).name("面霜").productType(1).status(1).build();
        when(productMapper.getById(1L)).thenReturn(product);
        when(productSkuMapper.minOnSalePrice(1L)).thenReturn(new BigDecimal("88.00"));

        ProductSkuDTO dto = new ProductSkuDTO();
        dto.setSpuId(1L);
        dto.setName("面霜 30ml");
        dto.setPrice(new BigDecimal("88.00"));
        dto.setStock(5);

        productService.addSku(dto);

        ArgumentCaptor<ProductSku> captor = ArgumentCaptor.forClass(ProductSku.class);
        verify(productSkuMapper).insert(captor.capture());
        assertThat(captor.getValue().getSpecJson()).isEqualTo("{}");
        assertThat(captor.getValue().getStatus()).isEqualTo(1);
        verify(productMapper).updatePrice(1L, new BigDecimal("88.00"));
    }

    @Test
    void listForUser_onlyReturnsProductsWithActiveSkus() {
        ProductVO withSku = ProductVO.builder().spuId(1L).name("面霜").build();
        when(productMapper.listOnSale(1L, 1)).thenReturn(Arrays.asList(withSku));
        when(productSkuMapper.listBySpuIds(Collections.singletonList(1L), 1)).thenReturn(
                Collections.singletonList(ProductSku.builder().skuId(1001L).spuId(1L).price(new BigDecimal("129.00")).status(1).build()));

        assertThat(productService.listForUser(1L)).hasSize(1).first()
                .extracting(ProductVO::getSkus).asList().hasSize(1);
    }
}
