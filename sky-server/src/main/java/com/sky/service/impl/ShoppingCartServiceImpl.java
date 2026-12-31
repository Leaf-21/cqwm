package com.sky.service.impl;

import com.sky.constant.MallMessageConstant;
import com.sky.constant.ProductStatusConstant;
import com.sky.context.BaseContext;
import com.sky.dto.ShoppingCartDTO;
import com.sky.entity.Product;
import com.sky.entity.ProductSku;
import com.sky.entity.ShoppingCart;
import com.sky.exception.ShoppingCartBusinessException;
import com.sky.exception.UserNotLoginException;
import com.sky.mapper.ProductMapper;
import com.sky.mapper.ProductSkuMapper;
import com.sky.mapper.ShoppingCartMapper;
import com.sky.service.ShoppingCartService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

@Service
@Slf4j
public class ShoppingCartServiceImpl implements ShoppingCartService {

    @Autowired
    private ShoppingCartMapper shoppingCartMapper;

    @Autowired
    private ProductSkuMapper productSkuMapper;

    @Autowired
    private ProductMapper productMapper;

    @Override
    public void addShoppingCart(ShoppingCartDTO shoppingCartDTO) {
        if (shoppingCartDTO == null || shoppingCartDTO.getSkuId() == null) {
            throw new ShoppingCartBusinessException(MallMessageConstant.CART_SKU_REQUIRED);
        }
        Long userId = requireUserId();

        ProductSku sku = productSkuMapper.getById(shoppingCartDTO.getSkuId());
        if (sku == null) {
            throw new ShoppingCartBusinessException(MallMessageConstant.PRODUCT_SKU_NOT_FOUND);
        }
        Product product = productMapper.getById(sku.getSpuId());
        if (product == null) {
            throw new ShoppingCartBusinessException(MallMessageConstant.PRODUCT_NOT_FOUND);
        }
        if (!ProductStatusConstant.ON_SALE.equals(product.getStatus())) {
            throw new ShoppingCartBusinessException(MallMessageConstant.PRODUCT_NOT_ON_SALE);
        }
        if (!ProductStatusConstant.ON_SALE.equals(sku.getStatus())) {
            throw new ShoppingCartBusinessException(MallMessageConstant.PRODUCT_SKU_NOT_ON_SALE);
        }

        ShoppingCart query = ShoppingCart.builder()
                .userId(userId)
                .skuId(sku.getSkuId())
                .build();
        List<ShoppingCart> existing = shoppingCartMapper.list(query);
        if (!CollectionUtils.isEmpty(existing)) {
            ShoppingCart cart = existing.get(0);
            int newNumber = cart.getNumber() + 1;
            cart.setNumber(newNumber);
            cart.setAmount(sku.getPrice().multiply(BigDecimal.valueOf(newNumber)));
            shoppingCartMapper.updateNumberById(cart);
        } else {
            ShoppingCart cart = ShoppingCart.builder()
                    .name(buildCartName(product, sku))
                    .image(StringUtils.hasText(sku.getImage()) ? sku.getImage() : product.getImage())
                    .userId(userId)
                    .spuId(product.getSpuId())
                    .skuId(sku.getSkuId())
                    .specJson(sku.getSpecJson())
                    .number(1)
                    .amount(sku.getPrice())
                    .createTime(LocalDateTime.now())
                    .build();
            shoppingCartMapper.insert(cart);
        }
    }

    @Override
    public List<ShoppingCart> showShoppingCart() {
        ShoppingCart query = ShoppingCart.builder()
                .userId(requireUserId())
                .build();
        return shoppingCartMapper.list(query);
    }

    @Override
    public void cleanShoppingCart() {
        shoppingCartMapper.deleteByUserId(requireUserId());
    }

    @Override
    public void subShoppingCart(ShoppingCartDTO shoppingCartDTO) {
        if (shoppingCartDTO == null || shoppingCartDTO.getSkuId() == null) {
            throw new ShoppingCartBusinessException(MallMessageConstant.CART_SKU_REQUIRED);
        }
        Long userId = requireUserId();
        ShoppingCart query = ShoppingCart.builder()
                .userId(userId)
                .skuId(shoppingCartDTO.getSkuId())
                .build();
        List<ShoppingCart> list = shoppingCartMapper.list(query);
        if (CollectionUtils.isEmpty(list)) {
            return;
        }
        ShoppingCart cart = list.get(0);
        int number = cart.getNumber();
        if (number <= 1) {
            shoppingCartMapper.deleteById(cart.getId());
            return;
        }
        int newNumber = number - 1;
        ProductSku sku = productSkuMapper.getById(cart.getSkuId());
        BigDecimal unitPrice = sku != null
                ? sku.getPrice()
                : cart.getAmount().divide(BigDecimal.valueOf(number), 2, RoundingMode.HALF_UP);
        cart.setNumber(newNumber);
        cart.setAmount(unitPrice.multiply(BigDecimal.valueOf(newNumber)));
        shoppingCartMapper.updateNumberById(cart);
    }

    private Long requireUserId() {
        Long userId = BaseContext.getCurrentId();
        if (userId == null) {
            throw new UserNotLoginException();
        }
        return userId;
    }

    private String buildCartName(Product product, ProductSku sku) {
        if (!StringUtils.hasText(sku.getName()) || sku.getName().equals(product.getName())) {
            return product.getName();
        }
        if (sku.getName().startsWith(product.getName())) {
            return sku.getName();
        }
        return product.getName() + " " + sku.getName();
    }
}
