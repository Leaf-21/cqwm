package com.sky.service.impl;

import com.sky.dto.ComboDTO;
import com.sky.dto.ComboItemDTO;
import com.sky.entity.ComboItem;
import com.sky.entity.Product;
import com.sky.entity.ProductSku;
import com.sky.exception.ComboBusinessException;
import com.sky.mapper.ComboMapper;
import com.sky.mapper.OrderDetailMapper;
import com.sky.mapper.ProductMapper;
import com.sky.mapper.ProductSkuMapper;
import com.sky.mapper.ShoppingCartMapper;
import com.sky.vo.ComboVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ComboServiceImplTest {

    @Mock
    private ComboMapper comboMapper;
    @Mock
    private ProductMapper productMapper;
    @Mock
    private ProductSkuMapper productSkuMapper;
    @Mock
    private OrderDetailMapper orderDetailMapper;
    @Mock
    private ShoppingCartMapper shoppingCartMapper;

    @InjectMocks
    private ComboServiceImpl comboService;

    @Test
    @SuppressWarnings("unchecked")
    void save_createsComboProductDefaultSkuAndItems() {
        ComboItemDTO itemDTO = new ComboItemDTO();
        itemDTO.setSkuId(1008L);
        itemDTO.setCopies(2);

        ComboDTO dto = new ComboDTO();
        dto.setName("暖心组合");
        dto.setCategoryId(6L);
        dto.setPrice(new BigDecimal("99.00"));
        dto.setStock(5);
        dto.setStatus(1);
        dto.setItems(Collections.singletonList(itemDTO));

        doAnswer(invocation -> {
            Product p = invocation.getArgument(0);
            p.setSpuId(30L);
            return null;
        }).when(productMapper).insert(any(Product.class));

        Product component = Product.builder().spuId(5L).name("咖啡").productType(1).status(1).build();
        ProductSku componentSku = ProductSku.builder().skuId(1008L).spuId(5L).name("挂耳咖啡 10包")
                .price(new BigDecimal("59.00")).status(1).build();
        when(productSkuMapper.getById(1008L)).thenReturn(componentSku);
        when(productMapper.getById(5L)).thenReturn(component);

        Long spuId = comboService.save(dto);

        assertThat(spuId).isEqualTo(30L);
        ArgumentCaptor<Product> productCaptor = ArgumentCaptor.forClass(Product.class);
        verify(productMapper).insert(productCaptor.capture());
        assertThat(productCaptor.getValue().getProductType()).isEqualTo(2);

        ArgumentCaptor<ProductSku> skuCaptor = ArgumentCaptor.forClass(ProductSku.class);
        verify(productSkuMapper).insert(skuCaptor.capture());
        ProductSku defaultSku = skuCaptor.getValue();
        assertThat(defaultSku.getSpuId()).isEqualTo(30L);
        assertThat(defaultSku.getStock()).isEqualTo(5);
        assertThat(defaultSku.getSpecJson()).contains("套餐");
        assertThat(defaultSku.getPrice()).isEqualByComparingTo("99.00");

        ArgumentCaptor<List<ComboItem>> itemCaptor = ArgumentCaptor.forClass(List.class);
        verify(comboMapper).insertItems(itemCaptor.capture());
        assertThat(itemCaptor.getValue()).hasSize(1);
        assertThat(itemCaptor.getValue().get(0).getComboSpuId()).isEqualTo(30L);
        assertThat(itemCaptor.getValue().get(0).getSkuId()).isEqualTo(1008L);
        assertThat(itemCaptor.getValue().get(0).getCopies()).isEqualTo(2);
        assertThat(itemCaptor.getValue().get(0).getName()).isEqualTo("挂耳咖啡 10包");
    }

    @Test
    void save_withoutName_throws() {
        ComboDTO dto = new ComboDTO();
        dto.setCategoryId(6L);
        dto.setPrice(BigDecimal.ONE);

        assertThatThrownBy(() -> comboService.save(dto))
                .isInstanceOf(ComboBusinessException.class)
                .hasMessageContaining("名称");
        verify(productMapper, never()).insert(any());
    }

    @Test
    void startOrStop_enableWithOffShelfComponent_throws() {
        when(productMapper.getById(8L)).thenReturn(Product.builder().spuId(8L).productType(2).status(0).build());
        when(productSkuMapper.listBySpuId(8L, null)).thenReturn(Collections.singletonList(
                ProductSku.builder().skuId(2001L).spuId(8L).status(0).build()));
        when(comboMapper.getItemsByComboSpuId(8L)).thenReturn(Collections.singletonList(
                ComboItem.builder().comboSpuId(8L).skuId(1001L).copies(1).build()));
        ProductSku offShelf = ProductSku.builder().skuId(1001L).spuId(1L).status(0).build();
        when(productSkuMapper.getById(1001L)).thenReturn(offShelf);

        assertThatThrownBy(() -> comboService.startOrStop(1, 8L))
                .isInstanceOf(ComboBusinessException.class)
                .hasMessageContaining("未上架");
        verify(productMapper, never()).update(any());
    }

    @Test
    void deleteBatch_onSaleCombo_throws() {
        when(productMapper.getById(8L)).thenReturn(Product.builder().spuId(8L).productType(2).status(1).build());

        assertThatThrownBy(() -> comboService.deleteBatch(Collections.singletonList(8L)))
                .isInstanceOf(ComboBusinessException.class)
                .hasMessageContaining("上架");
        verify(comboMapper, never()).deleteItemsByComboSpuId(any());
    }

    @Test
    void deleteBatch_referencedByOrder_throws() {
        when(productMapper.getById(8L)).thenReturn(Product.builder().spuId(8L).productType(2).status(0).build());
        when(orderDetailMapper.countByProductId(8L)).thenReturn(1);

        assertThatThrownBy(() -> comboService.deleteBatch(Collections.singletonList(8L)))
                .isInstanceOf(ComboBusinessException.class)
                .hasMessageContaining("订单");
        verify(productMapper, never()).deleteById(8L);
    }

    @Test
    void getById_fillsItems() {
        ComboVO vo = ComboVO.builder().spuId(8L).name("套装").build();
        when(comboMapper.getVOBySpuId(8L)).thenReturn(vo);
        when(comboMapper.getItemVOsByComboSpuId(8L)).thenReturn(Collections.emptyList());

        ComboVO result = comboService.getById(8L);

        assertThat(result.getSpuId()).isEqualTo(8L);
        assertThat(result.getItems()).isEmpty();
    }
}
