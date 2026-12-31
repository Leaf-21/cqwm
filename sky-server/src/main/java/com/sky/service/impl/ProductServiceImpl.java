package com.sky.service.impl;

import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import com.sky.constant.MallMessageConstant;
import com.sky.constant.ProductStatusConstant;
import com.sky.constant.ProductTypeConstant;
import com.sky.dto.ProductDTO;
import com.sky.dto.ProductPageQueryDTO;
import com.sky.dto.ProductSkuDTO;
import com.sky.entity.Product;
import com.sky.entity.ProductSku;
import com.sky.exception.ProductBusinessException;
import com.sky.mapper.ComboMapper;
import com.sky.mapper.OrderDetailMapper;
import com.sky.mapper.ProductMapper;
import com.sky.mapper.ProductSkuMapper;
import com.sky.mapper.ShoppingCartMapper;
import com.sky.result.PageResult;
import com.sky.service.KnowledgeIndexService;
import com.sky.service.ProductService;
import com.sky.vo.ProductSkuVO;
import com.sky.vo.ProductVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Slf4j
public class ProductServiceImpl implements ProductService {

    @Autowired
    private ProductMapper productMapper;

    @Autowired
    private ProductSkuMapper productSkuMapper;

    @Autowired
    private ComboMapper comboMapper;

    @Autowired
    private OrderDetailMapper orderDetailMapper;

    @Autowired
    private ShoppingCartMapper shoppingCartMapper;

    @Autowired(required = false)
    private KnowledgeIndexService knowledgeIndexService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long save(ProductDTO productDTO) {
        validateProduct(productDTO, true);
        if (productDTO.getProductType() == null) {
            productDTO.setProductType(ProductTypeConstant.NORMAL);
        }
        if (productDTO.getStatus() == null) {
            productDTO.setStatus(ProductStatusConstant.ON_SALE);
        }
        if (productDTO.getPrice() == null) {
            productDTO.setPrice(resolveMinSkuPrice(productDTO.getSkus()));
        }
        if (productDTO.getPrice() == null) {
            throw new ProductBusinessException("商品价格不能为空");
        }

        Product product = new Product();
        BeanUtils.copyProperties(productDTO, product, "skus");
        productMapper.insert(product);

        if (!CollectionUtils.isEmpty(productDTO.getSkus())) {
            for (ProductSkuDTO skuDTO : productDTO.getSkus()) {
                insertSkuInternal(product.getSpuId(), product, skuDTO);
            }
        }
        refreshPrice(product.getSpuId());
        safeReindexProduct(product.getSpuId());
        log.info("新增商品成功，spuId={}", product.getSpuId());
        return product.getSpuId();
    }

    @Override
    public PageResult pageQuery(ProductPageQueryDTO productPageQueryDTO) {
        if (productPageQueryDTO.getProductType() == null) {
            productPageQueryDTO.setProductType(ProductTypeConstant.NORMAL);
        }
        PageHelper.startPage(productPageQueryDTO.getPage(), productPageQueryDTO.getPageSize());
        Page<ProductVO> page = productMapper.pageQuery(productPageQueryDTO);
        fillSkus(page.getResult(), null);
        return new PageResult(page.getTotal(), new ArrayList<>(page.getResult()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteBatch(List<Long> spuIds) {
        if (CollectionUtils.isEmpty(spuIds)) {
            return;
        }
        for (Long spuId : spuIds) {
            Product product = productMapper.getById(spuId);
            if (product == null) {
                throw new ProductBusinessException(MallMessageConstant.PRODUCT_NOT_FOUND);
            }
            if (ProductStatusConstant.ON_SALE.equals(product.getStatus())) {
                throw new ProductBusinessException(
                        ProductTypeConstant.COMBO.equals(product.getProductType())
                                ? MallMessageConstant.COMBO_ON_SALE_CANNOT_DELETE
                                : MallMessageConstant.PRODUCT_ON_SALE_CANNOT_DELETE);
            }
            deleteOne(product);
        }
    }

    private void deleteOne(Product product) {
        Long spuId = product.getSpuId();
        List<ProductSku> skus = productSkuMapper.listBySpuId(spuId, null);
        if (ProductTypeConstant.COMBO.equals(product.getProductType())) {
            if (orderDetailMapper.countByProductId(spuId) > 0) {
                throw new ProductBusinessException(MallMessageConstant.COMBO_BE_RELATED_BY_ORDER);
            }
            comboMapper.deleteItemsByComboSpuId(spuId);
        } else {
            if (!CollectionUtils.isEmpty(skus)) {
                List<Long> skuIds = skus.stream().map(ProductSku::getSkuId).collect(Collectors.toList());
                if (comboMapper.countBySkuIds(skuIds) > 0) {
                    throw new ProductBusinessException(MallMessageConstant.PRODUCT_SKU_BE_RELATED_BY_COMBO);
                }
            }
        }
        List<Long> skuIds = new ArrayList<>();
        for (ProductSku sku : skus) {
            skuIds.add(sku.getSkuId());
            shoppingCartMapper.deleteBySkuId(sku.getSkuId());
        }
        productSkuMapper.deleteBySpuId(spuId);
        productMapper.deleteById(spuId);
        safeRemoveSkuDocs(skuIds);
        log.info("删除商品成功，spuId={}", spuId);
    }

    @Override
    public ProductVO getById(Long spuId) {
        ProductVO productVO = productMapper.getVOById(spuId);
        if (productVO == null) {
            throw new ProductBusinessException(MallMessageConstant.PRODUCT_NOT_FOUND);
        }
        productVO.setSkus(toSkuVOList(productSkuMapper.listBySpuId(spuId, null)));
        return productVO;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(ProductDTO productDTO) {
        if (productDTO.getSpuId() == null) {
            throw new ProductBusinessException(MallMessageConstant.PRODUCT_NOT_FOUND);
        }
        Product existing = productMapper.getById(productDTO.getSpuId());
        if (existing == null) {
            throw new ProductBusinessException(MallMessageConstant.PRODUCT_NOT_FOUND);
        }
        if (!ProductTypeConstant.NORMAL.equals(existing.getProductType())) {
            throw new ProductBusinessException("组合套餐请通过组合套餐接口修改");
        }
        if (productDTO.getName() != null && !StringUtils.hasText(productDTO.getName())) {
            throw new ProductBusinessException("商品名称不能为空");
        }
        if (productDTO.getPrice() != null && productDTO.getPrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new ProductBusinessException(MallMessageConstant.PRODUCT_SKU_INVALID);
        }

        Product product = new Product();
        product.setSpuId(productDTO.getSpuId());
        product.setName(productDTO.getName());
        product.setCategoryId(productDTO.getCategoryId());
        product.setPrice(productDTO.getPrice());
        product.setImage(productDTO.getImage());
        product.setDescription(productDTO.getDescription());
        product.setSellingPoint(productDTO.getSellingPoint());
        product.setStatus(productDTO.getStatus());
        productMapper.update(product);

        if (!CollectionUtils.isEmpty(productDTO.getSkus())) {
            for (ProductSkuDTO skuDTO : productDTO.getSkus()) {
                if (skuDTO.getSkuId() == null) {
                    insertSkuInternal(existing.getSpuId(), existing, skuDTO);
                } else {
                    ProductSku sku = productSkuMapper.getById(skuDTO.getSkuId());
                    if (sku == null || !existing.getSpuId().equals(sku.getSpuId())) {
                        throw new ProductBusinessException(MallMessageConstant.PRODUCT_SKU_NOT_FOUND);
                    }
                    fillSkuForUpdate(sku, skuDTO);
                    productSkuMapper.update(sku);
                }
            }
        }
        refreshPrice(existing.getSpuId());
        safeReindexProduct(existing.getSpuId());
    }

    @Override
    public List<ProductVO> list(Long categoryId) {
        return listForUser(categoryId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void startOrStop(Integer status, Long spuId) {
        validateStatus(status);
        Product product = productMapper.getById(spuId);
        if (product == null) {
            throw new ProductBusinessException(MallMessageConstant.PRODUCT_NOT_FOUND);
        }
        updateProductStatus(spuId, status);
        List<Long> affectedComboIds = new ArrayList<>();

        if (ProductTypeConstant.COMBO.equals(product.getProductType())) {
            // 组合套餐的默认 SKU 跟随组合状态
            for (ProductSku sku : productSkuMapper.listBySpuId(spuId, null)) {
                updateSkuStatus(sku.getSkuId(), status);
            }
        } else if (ProductStatusConstant.OFF_SHELF.equals(status)) {
            // 下架普通商品时，联动下架包含其 SKU 的组合套餐
            List<Long> comboSpuIds = comboMapper.getComboSpuIdsBySpuId(spuId);
            for (Long comboSpuId : comboSpuIds) {
                Product combo = productMapper.getById(comboSpuId);
                if (combo != null && ProductStatusConstant.ON_SALE.equals(combo.getStatus())) {
                    updateProductStatus(comboSpuId, ProductStatusConstant.OFF_SHELF);
                    for (ProductSku comboSkuc : productSkuMapper.listBySpuId(comboSpuId, null)) {
                        updateSkuStatus(comboSkuc.getSkuId(), ProductStatusConstant.OFF_SHELF);
                    }
                    affectedComboIds.add(comboSpuId);
                }
            }
        }
        safeReindexProduct(spuId);
        for (Long comboSpuId : affectedComboIds) {
            safeReindexProduct(comboSpuId);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addSku(ProductSkuDTO productSkuDTO) {
        if (productSkuDTO.getSpuId() == null) {
            throw new ProductBusinessException(MallMessageConstant.PRODUCT_NOT_FOUND);
        }
        Product product = productMapper.getById(productSkuDTO.getSpuId());
        if (product == null) {
            throw new ProductBusinessException(MallMessageConstant.PRODUCT_NOT_FOUND);
        }
        if (!ProductTypeConstant.NORMAL.equals(product.getProductType())) {
            throw new ProductBusinessException("组合套餐的 SKU 由组合套餐接口维护");
        }
        insertSkuInternal(product.getSpuId(), product, productSkuDTO);
        refreshPrice(product.getSpuId());
        safeReindexProduct(product.getSpuId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSku(ProductSkuDTO productSkuDTO) {
        if (productSkuDTO.getSkuId() == null) {
            throw new ProductBusinessException(MallMessageConstant.PRODUCT_SKU_NOT_FOUND);
        }
        ProductSku sku = productSkuMapper.getById(productSkuDTO.getSkuId());
        if (sku == null) {
            throw new ProductBusinessException(MallMessageConstant.PRODUCT_SKU_NOT_FOUND);
        }
        Product product = productMapper.getById(sku.getSpuId());
        if (product != null && !ProductTypeConstant.NORMAL.equals(product.getProductType())) {
            throw new ProductBusinessException("组合套餐的 SKU 由组合套餐接口维护");
        }
        fillSkuForUpdate(sku, productSkuDTO);
        productSkuMapper.update(sku);
        refreshPrice(sku.getSpuId());
        safeReindexProduct(sku.getSpuId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSku(Long skuId) {
        ProductSku sku = productSkuMapper.getById(skuId);
        if (sku == null) {
            throw new ProductBusinessException(MallMessageConstant.PRODUCT_SKU_NOT_FOUND);
        }
        if (comboMapper.countBySkuId(skuId) > 0) {
            throw new ProductBusinessException(MallMessageConstant.PRODUCT_SKU_BE_RELATED_BY_COMBO);
        }
        shoppingCartMapper.deleteBySkuId(skuId);
        productSkuMapper.deleteById(skuId);
        refreshPrice(sku.getSpuId());
        safeRemoveSkuDocs(Collections.singletonList(skuId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void startOrStopSku(Integer status, Long skuId) {
        validateStatus(status);
        ProductSku sku = productSkuMapper.getById(skuId);
        if (sku == null) {
            throw new ProductBusinessException(MallMessageConstant.PRODUCT_SKU_NOT_FOUND);
        }
        updateSkuStatus(skuId, status);
        refreshPrice(sku.getSpuId());
        safeReindexProduct(sku.getSpuId());
    }

    @Override
    public List<ProductVO> listForUser(Long categoryId) {
        List<ProductVO> products = productMapper.listOnSale(categoryId, ProductTypeConstant.NORMAL);
        fillSkus(products, ProductStatusConstant.ON_SALE);
        return products.stream().filter(p -> !CollectionUtils.isEmpty(p.getSkus())).collect(Collectors.toList());
    }

    @Override
    public ProductVO getDetailForUser(Long spuId) {
        Product product = productMapper.getById(spuId);
        if (product == null || !ProductTypeConstant.NORMAL.equals(product.getProductType())) {
            throw new ProductBusinessException(MallMessageConstant.PRODUCT_NOT_FOUND);
        }
        if (!ProductStatusConstant.ON_SALE.equals(product.getStatus())) {
            throw new ProductBusinessException(MallMessageConstant.PRODUCT_NOT_ON_SALE);
        }
        ProductVO productVO = productMapper.getVOById(spuId);
        productVO.setSkus(toSkuVOList(productSkuMapper.listBySpuId(spuId, ProductStatusConstant.ON_SALE)));
        if (CollectionUtils.isEmpty(productVO.getSkus())) {
            throw new ProductBusinessException(MallMessageConstant.PRODUCT_NOT_ON_SALE);
        }
        return productVO;
    }

    @Override
    public List<ProductVO> searchOnSale(String keyword, Long categoryId) {
        if (!StringUtils.hasText(keyword)) {
            return listForUser(categoryId);
        }
        List<ProductVO> products = productMapper.searchOnSale(keyword.trim(), categoryId, ProductTypeConstant.NORMAL);
        fillSkus(products, ProductStatusConstant.ON_SALE);
        return products.stream().filter(p -> !CollectionUtils.isEmpty(p.getSkus())).collect(Collectors.toList());
    }

    @Override
    public void refreshPrice(Long spuId) {
        BigDecimal minPrice = productSkuMapper.minOnSalePrice(spuId);
        if (minPrice != null) {
            productMapper.updatePrice(spuId, minPrice);
        }
    }

    private void validateProduct(ProductDTO productDTO, boolean isCreate) {
        if (productDTO == null) {
            throw new ProductBusinessException(MallMessageConstant.PRODUCT_NOT_FOUND);
        }
        if (isCreate) {
            if (!StringUtils.hasText(productDTO.getName())) {
                throw new ProductBusinessException("商品名称不能为空");
            }
            if (productDTO.getCategoryId() == null) {
                throw new ProductBusinessException("商品分类不能为空");
            }
        }
        if (productDTO.getPrice() != null && productDTO.getPrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new ProductBusinessException(MallMessageConstant.PRODUCT_SKU_INVALID);
        }
        if (!CollectionUtils.isEmpty(productDTO.getSkus())) {
            for (ProductSkuDTO sku : productDTO.getSkus()) {
                validateSkuValues(sku);
            }
        }
    }

    private void validateSkuValues(ProductSkuDTO skuDTO) {
        if (skuDTO == null || skuDTO.getPrice() == null || skuDTO.getPrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new ProductBusinessException(MallMessageConstant.PRODUCT_SKU_INVALID);
        }
        if (skuDTO.getStock() != null && skuDTO.getStock() < 0) {
            throw new ProductBusinessException(MallMessageConstant.PRODUCT_SKU_INVALID);
        }
    }

    private BigDecimal resolveMinSkuPrice(List<ProductSkuDTO> skus) {
        if (CollectionUtils.isEmpty(skus)) {
            return null;
        }
        return skus.stream().map(ProductSkuDTO::getPrice)
                .filter(p -> p != null && p.compareTo(BigDecimal.ZERO) >= 0)
                .min(BigDecimal::compareTo).orElse(null);
    }

    private void insertSkuInternal(Long spuId, Product product, ProductSkuDTO skuDTO) {
        validateSkuValues(skuDTO);
        ProductSku sku = new ProductSku();
        sku.setSpuId(spuId);
        sku.setName(StringUtils.hasText(skuDTO.getName()) ? skuDTO.getName() : product.getName());
        sku.setSpecJson(StringUtils.hasText(skuDTO.getSpecJson()) ? skuDTO.getSpecJson() : "{}");
        sku.setPrice(skuDTO.getPrice());
        sku.setStock(skuDTO.getStock() == null ? 0 : skuDTO.getStock());
        sku.setImage(StringUtils.hasText(skuDTO.getImage()) ? skuDTO.getImage() : product.getImage());
        Integer status = skuDTO.getStatus() != null ? skuDTO.getStatus()
                : (product.getStatus() != null ? product.getStatus() : ProductStatusConstant.ON_SALE);
        validateStatus(status);
        sku.setStatus(status);
        LocalDateTime now = LocalDateTime.now();
        sku.setCreateTime(now);
        sku.setUpdateTime(now);
        productSkuMapper.insert(sku);
    }

    private void fillSkuForUpdate(ProductSku sku, ProductSkuDTO skuDTO) {
        if (skuDTO.getName() != null) {
            if (!StringUtils.hasText(skuDTO.getName())) {
                throw new ProductBusinessException("SKU 名称不能为空");
            }
            sku.setName(skuDTO.getName());
        }
        if (skuDTO.getSpecJson() != null) {
            sku.setSpecJson(StringUtils.hasText(skuDTO.getSpecJson()) ? skuDTO.getSpecJson() : "{}");
        }
        if (skuDTO.getPrice() != null) {
            if (skuDTO.getPrice().compareTo(BigDecimal.ZERO) < 0) {
                throw new ProductBusinessException(MallMessageConstant.PRODUCT_SKU_INVALID);
            }
            sku.setPrice(skuDTO.getPrice());
        }
        if (skuDTO.getStock() != null) {
            if (skuDTO.getStock() < 0) {
                throw new ProductBusinessException(MallMessageConstant.PRODUCT_SKU_INVALID);
            }
            sku.setStock(skuDTO.getStock());
        }
        if (skuDTO.getImage() != null) {
            sku.setImage(skuDTO.getImage());
        }
        if (skuDTO.getStatus() != null) {
            validateStatus(skuDTO.getStatus());
            sku.setStatus(skuDTO.getStatus());
        }
        sku.setUpdateTime(LocalDateTime.now());
    }

    private void validateStatus(Integer status) {
        if (!ProductStatusConstant.ON_SALE.equals(status) && !ProductStatusConstant.OFF_SHELF.equals(status)) {
            throw new ProductBusinessException("商品状态不合法");
        }
    }

    private void updateProductStatus(Long spuId, Integer status) {
        Product update = new Product();
        update.setSpuId(spuId);
        update.setStatus(status);
        productMapper.update(update);
    }

    private void updateSkuStatus(Long skuId, Integer status) {
        ProductSku update = new ProductSku();
        update.setSkuId(skuId);
        update.setStatus(status);
        update.setUpdateTime(LocalDateTime.now());
        productSkuMapper.update(update);
    }

    /**
     * 商品/SKU 变化后刷新 RAG 知识库；索引失败不影响主业务事务
     */
    private void safeReindexProduct(Long spuId) {
        if (knowledgeIndexService == null || spuId == null) {
            return;
        }
        try {
            knowledgeIndexService.reindexProduct(spuId);
        } catch (Exception e) {
            log.warn("刷新商品知识库失败（spuId={}）：{}", spuId, e.getMessage());
        }
    }

    private void safeRemoveSkuDocs(List<Long> skuIds) {
        if (knowledgeIndexService == null || CollectionUtils.isEmpty(skuIds)) {
            return;
        }
        try {
            knowledgeIndexService.removeSkuDocs(skuIds);
        } catch (Exception e) {
            log.warn("移除 SKU 知识文档失败（skuIds={}）：{}", skuIds, e.getMessage());
        }
    }

    private void fillSkus(List<ProductVO> products, Integer skuStatus) {
        if (CollectionUtils.isEmpty(products)) {
            return;
        }
        List<Long> spuIds = products.stream().map(ProductVO::getSpuId).collect(Collectors.toList());
        List<ProductSku> allSkus = productSkuMapper.listBySpuIds(spuIds, skuStatus);
        Map<Long, List<ProductSkuVO>> skuMap = new HashMap<>();
        for (ProductSku sku : allSkus) {
            skuMap.computeIfAbsent(sku.getSpuId(), k -> new ArrayList<>()).add(toSkuVO(sku));
        }
        for (ProductVO product : products) {
            product.setSkus(skuMap.getOrDefault(product.getSpuId(), Collections.emptyList()));
        }
    }

    private List<ProductSkuVO> toSkuVOList(List<ProductSku> skus) {
        if (CollectionUtils.isEmpty(skus)) {
            return new ArrayList<>();
        }
        return skus.stream().map(this::toSkuVO).collect(Collectors.toList());
    }

    private ProductSkuVO toSkuVO(ProductSku sku) {
        ProductSkuVO vo = new ProductSkuVO();
        BeanUtils.copyProperties(sku, vo);
        return vo;
    }
}
