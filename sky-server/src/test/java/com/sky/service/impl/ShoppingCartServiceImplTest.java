package com.sky.service.impl;

import com.sky.context.BaseContext;
import com.sky.dto.ShoppingCartDTO;
import com.sky.entity.Product;
import com.sky.entity.ProductSku;
import com.sky.entity.ShoppingCart;
import com.sky.exception.ShoppingCartBusinessException;
import com.sky.mapper.ProductMapper;
import com.sky.mapper.ProductSkuMapper;
import com.sky.mapper.ShoppingCartMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ShoppingCartServiceImplTest {

    @Mock
    private ShoppingCartMapper shoppingCartMapper;
    @Mock
    private ProductSkuMapper productSkuMapper;
    @Mock
    private ProductMapper productMapper;

    @InjectMocks
    private ShoppingCartServiceImpl shoppingCartService;

    @BeforeEach
    void setUp() {
        BaseContext.setCurrentId(1L);
    }

    @AfterEach
    void tearDown() {
        BaseContext.removeCurrentId();
    }

    private ProductSku activeSku() {
        return ProductSku.builder().skuId(1001L).spuId(1L).name("敏感肌修护保湿面霜 50ml")
                .specJson("{\"规格\":\"50ml\"}").price(new BigDecimal("129.00")).stock(100).status(1).build();
    }

    private Product activeProduct() {
        return Product.builder().spuId(1L).name("敏感肌修护保湿面霜").status(1).productType(1).build();
    }

    @Test
    void addShoppingCart_newSku_insertsSnapshotRow() {
        when(productSkuMapper.getById(1001L)).thenReturn(activeSku());
        when(productMapper.getById(1L)).thenReturn(activeProduct());
        when(shoppingCartMapper.list(any())).thenReturn(Collections.emptyList());

        ShoppingCartDTO dto = new ShoppingCartDTO();
        dto.setSkuId(1001L);
        shoppingCartService.addShoppingCart(dto);

        ArgumentCaptor<ShoppingCart> captor = ArgumentCaptor.forClass(ShoppingCart.class);
        verify(shoppingCartMapper).insert(captor.capture());
        ShoppingCart cart = captor.getValue();
        assertThat(cart.getUserId()).isEqualTo(1L);
        assertThat(cart.getSpuId()).isEqualTo(1L);
        assertThat(cart.getSkuId()).isEqualTo(1001L);
        assertThat(cart.getSpecJson()).isEqualTo("{\"规格\":\"50ml\"}");
        assertThat(cart.getNumber()).isEqualTo(1);
        assertThat(cart.getAmount()).isEqualByComparingTo("129.00");
        assertThat(cart.getName()).isEqualTo("敏感肌修护保湿面霜 50ml");
    }

    @Test
    void addShoppingCart_existingSku_incrementsNumberAndAmount() {
        when(productSkuMapper.getById(1001L)).thenReturn(activeSku());
        when(productMapper.getById(1L)).thenReturn(activeProduct());
        ShoppingCart existing = ShoppingCart.builder().id(5L).userId(1L).skuId(1001L)
                .number(2).amount(new BigDecimal("258.00")).build();
        when(shoppingCartMapper.list(any())).thenReturn(Collections.singletonList(existing));

        ShoppingCartDTO dto = new ShoppingCartDTO();
        dto.setSkuId(1001L);
        shoppingCartService.addShoppingCart(dto);

        ArgumentCaptor<ShoppingCart> captor = ArgumentCaptor.forClass(ShoppingCart.class);
        verify(shoppingCartMapper).updateNumberById(captor.capture());
        assertThat(captor.getValue().getNumber()).isEqualTo(3);
        assertThat(captor.getValue().getAmount()).isEqualByComparingTo("387.00");
        verify(shoppingCartMapper, never()).insert(any());
    }

    @Test
    void addShoppingCart_missingSkuId_throws() {
        assertThatThrownBy(() -> shoppingCartService.addShoppingCart(new ShoppingCartDTO()))
                .isInstanceOf(ShoppingCartBusinessException.class)
                .hasMessageContaining("skuId");
    }

    @Test
    void addShoppingCart_offShelfSku_throws() {
        ProductSku sku = activeSku();
        sku.setStatus(0);
        when(productSkuMapper.getById(1001L)).thenReturn(sku);
        when(productMapper.getById(1L)).thenReturn(activeProduct());

        ShoppingCartDTO dto = new ShoppingCartDTO();
        dto.setSkuId(1001L);
        assertThatThrownBy(() -> shoppingCartService.addShoppingCart(dto))
                .isInstanceOf(ShoppingCartBusinessException.class)
                .hasMessageContaining("下架");
        verify(shoppingCartMapper, never()).insert(any());
    }

    @Test
    void subShoppingCart_lastItem_deletesRow() {
        when(shoppingCartMapper.list(any())).thenReturn(Collections.singletonList(
                ShoppingCart.builder().id(5L).userId(1L).skuId(1001L).number(1).amount(new BigDecimal("129.00")).build()));

        ShoppingCartDTO dto = new ShoppingCartDTO();
        dto.setSkuId(1001L);
        shoppingCartService.subShoppingCart(dto);

        verify(shoppingCartMapper).deleteById(5L);
        verify(shoppingCartMapper, never()).updateNumberById(any());
    }
}
