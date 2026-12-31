package com.sky.service.impl;

import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import com.sky.constant.MallMessageConstant;
import com.sky.constant.ProductStatusConstant;
import com.sky.constant.ProductTypeConstant;
import com.sky.dto.ComboDTO;
import com.sky.dto.ComboItemDTO;
import com.sky.dto.ComboPageQueryDTO;
import com.sky.entity.ComboItem;
import com.sky.entity.Product;
import com.sky.entity.ProductSku;
import com.sky.exception.ComboBusinessException;
import com.sky.mapper.ComboMapper;
import com.sky.mapper.OrderDetailMapper;
import com.sky.mapper.ProductMapper;
import com.sky.mapper.ProductSkuMapper;
import com.sky.mapper.ShoppingCartMapper;
import com.sky.result.PageResult;
import com.sky.service.ComboService;
import com.sky.service.KnowledgeIndexService;
import com.sky.vo.ComboItemVO;
import com.sky.vo.ComboVO;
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
import java.util.List;
import java.util.stream.Collectors;

@Service
@Slf4j
public class ComboServiceImpl implements ComboService {

    private static final String DEFAULT_COMBO_SPEC = "{\"套餐\":\"默认\"}";

    @Autowired
    private ComboMapper comboMapper;

    @Autowired
    private ProductMapper productMapper;

    @Autowired
    private ProductSkuMapper productSkuMapper;

    @Autowired
    private OrderDetailMapper orderDetailMapper;

    @Autowired
    private ShoppingCartMapper shoppingCartMapper;

    @Autowired(required = false)
    private KnowledgeIndexService knowledgeIndexService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long save(ComboDTO comboDTO) {
        validateCombo(comboDTO, true);
        if (comboDTO.getStatus() == null) {
            comboDTO.setStatus(ProductStatusConstant.ON_SALE);
        }
        if (comboDTO.getStock() == null) {
            comboDTO.setStock(0);
        }

        Product product = new Product();
        BeanUtils.copyProperties(comboDTO, product, "items", "stock", "skuId");
        product.setSpuId(null);
        product.setProductType(ProductTypeConstant.COMBO);
        productMapper.insert(product);

        ProductSku defaultSku = buildDefaultSku(product, comboDTO.getStock());
        productSkuMapper.insert(defaultSku);

        List<ComboItem> items = buildItems(product.getSpuId(), comboDTO.getItems());
        if (items.isEmpty()) {
            throw new ComboBusinessException(MallMessageConstant.COMBO_ITEM_REQUIRED);
        }
        comboMapper.insertItems(items);
        safeReindexProduct(product.getSpuId());
        log.info("新增组合套餐成功，spuId={}，默认skuId={}", product.getSpuId(), defaultSku.getSkuId());
        return product.getSpuId();
    }

    @Override
    public PageResult pageQuery(ComboPageQueryDTO comboPageQueryDTO) {
        PageHelper.startPage(comboPageQueryDTO.getPage(), comboPageQueryDTO.getPageSize());
        Page<ComboVO> page = comboMapper.pageQuery(comboPageQueryDTO);
        for (ComboVO comboVO : page.getResult()) {
            comboVO.setItems(comboMapper.getItemVOsByComboSpuId(comboVO.getSpuId()));
        }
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
            if (product == null || !ProductTypeConstant.COMBO.equals(product.getProductType())) {
                throw new ComboBusinessException(MallMessageConstant.COMBO_NOT_FOUND);
            }
            if (ProductStatusConstant.ON_SALE.equals(product.getStatus())) {
                throw new ComboBusinessException(MallMessageConstant.COMBO_ON_SALE_CANNOT_DELETE);
            }
            if (orderDetailMapper.countByProductId(spuId) > 0) {
                throw new ComboBusinessException(MallMessageConstant.COMBO_BE_RELATED_BY_ORDER);
            }
            List<ProductSku> skus = productSkuMapper.listBySpuId(spuId, null);
            for (ProductSku sku : skus) {
                shoppingCartMapper.deleteBySkuId(sku.getSkuId());
            }
            comboMapper.deleteItemsByComboSpuId(spuId);
            productSkuMapper.deleteBySpuId(spuId);
            productMapper.deleteById(spuId);
            safeRemoveSkuDocs(skus.stream().map(ProductSku::getSkuId).collect(Collectors.toList()));
        }
    }

    @Override
    public ComboVO getById(Long spuId) {
        ComboVO comboVO = comboMapper.getVOBySpuId(spuId);
        if (comboVO == null) {
            throw new ComboBusinessException(MallMessageConstant.COMBO_NOT_FOUND);
        }
        comboVO.setItems(comboMapper.getItemVOsByComboSpuId(spuId));
        return comboVO;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(ComboDTO comboDTO) {
        if (comboDTO.getSpuId() == null) {
            throw new ComboBusinessException(MallMessageConstant.COMBO_NOT_FOUND);
        }
        Product existing = productMapper.getById(comboDTO.getSpuId());
        if (existing == null || !ProductTypeConstant.COMBO.equals(existing.getProductType())) {
            throw new ComboBusinessException(MallMessageConstant.COMBO_NOT_FOUND);
        }
        validateCombo(comboDTO, false);

        Product product = new Product();
        product.setSpuId(comboDTO.getSpuId());
        product.setName(comboDTO.getName());
        product.setCategoryId(comboDTO.getCategoryId());
        product.setPrice(comboDTO.getPrice());
        product.setImage(comboDTO.getImage());
        product.setDescription(comboDTO.getDescription());
        product.setStatus(comboDTO.getStatus());
        productMapper.update(product);

        List<ProductSku> skus = productSkuMapper.listBySpuId(existing.getSpuId(), null);
        if (!CollectionUtils.isEmpty(skus)) {
            ProductSku defaultSku = skus.get(0);
            ProductSku skuUpdate = new ProductSku();
            skuUpdate.setSkuId(defaultSku.getSkuId());
            skuUpdate.setName(comboDTO.getName() != null ? comboDTO.getName() : defaultSku.getName());
            skuUpdate.setPrice(comboDTO.getPrice());
            skuUpdate.setStock(comboDTO.getStock());
            skuUpdate.setImage(comboDTO.getImage());
            skuUpdate.setStatus(comboDTO.getStatus());
            skuUpdate.setUpdateTime(LocalDateTime.now());
            productSkuMapper.update(skuUpdate);
        }

        if (!CollectionUtils.isEmpty(comboDTO.getItems())) {
            List<ComboItem> items = buildItems(existing.getSpuId(), comboDTO.getItems());
            comboMapper.deleteItemsByComboSpuId(existing.getSpuId());
            comboMapper.insertItems(items);
        }
        safeReindexProduct(existing.getSpuId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void startOrStop(Integer status, Long spuId) {
        validateStatus(status);
        Product product = productMapper.getById(spuId);
        if (product == null || !ProductTypeConstant.COMBO.equals(product.getProductType())) {
            throw new ComboBusinessException(MallMessageConstant.COMBO_NOT_FOUND);
        }
        List<ProductSku> skus = productSkuMapper.listBySpuId(spuId, null);
        if (ProductStatusConstant.ON_SALE.equals(status)) {
            List<ComboItem> items = comboMapper.getItemsByComboSpuId(spuId);
            if (CollectionUtils.isEmpty(items)) {
                throw new ComboBusinessException(MallMessageConstant.COMBO_ENABLE_FAILED);
            }
            for (ComboItem item : items) {
                ProductSku sku = productSkuMapper.getById(item.getSkuId());
                Product component = sku == null ? null : productMapper.getById(sku.getSpuId());
                if (sku == null || component == null
                        || !ProductStatusConstant.ON_SALE.equals(sku.getStatus())
                        || !ProductStatusConstant.ON_SALE.equals(component.getStatus())) {
                    throw new ComboBusinessException(MallMessageConstant.COMBO_ENABLE_FAILED);
                }
            }
        }
        Product update = new Product();
        update.setSpuId(spuId);
        update.setStatus(status);
        productMapper.update(update);
        for (ProductSku sku : skus) {
            ProductSku skuUpdate = new ProductSku();
            skuUpdate.setSkuId(sku.getSkuId());
            skuUpdate.setStatus(status);
            skuUpdate.setUpdateTime(LocalDateTime.now());
            productSkuMapper.update(skuUpdate);
        }
        safeReindexProduct(spuId);
    }

    @Override
    public List<ComboVO> listForUser(Long categoryId) {
        List<ComboVO> combos = comboMapper.listOnSale(categoryId);
        for (ComboVO combo : combos) {
            combo.setItems(comboMapper.getItemVOsByComboSpuId(combo.getSpuId()));
        }
        return combos;
    }

    @Override
    public List<ComboItemVO> itemsForUser(Long spuId) {
        ComboVO comboVO = comboMapper.getVOBySpuId(spuId);
        if (comboVO == null || !ProductStatusConstant.ON_SALE.equals(comboVO.getStatus())) {
            throw new ComboBusinessException(MallMessageConstant.COMBO_NOT_ON_SALE);
        }
        if (comboVO.getSkuId() == null) {
            throw new ComboBusinessException(MallMessageConstant.COMBO_NOT_ON_SALE);
        }
        ProductSku sku = productSkuMapper.getById(comboVO.getSkuId());
        if (sku == null || !ProductStatusConstant.ON_SALE.equals(sku.getStatus())) {
            throw new ComboBusinessException(MallMessageConstant.COMBO_NOT_ON_SALE);
        }
        return comboMapper.getItemVOsByComboSpuId(spuId);
    }

    private void validateCombo(ComboDTO comboDTO, boolean isCreate) {
        if (isCreate) {
            if (!StringUtils.hasText(comboDTO.getName())) {
                throw new ComboBusinessException("组合套餐名称不能为空");
            }
            if (comboDTO.getCategoryId() == null) {
                throw new ComboBusinessException("组合套餐分类不能为空");
            }
            if (comboDTO.getPrice() == null || comboDTO.getPrice().compareTo(BigDecimal.ZERO) < 0) {
                throw new ComboBusinessException("组合套餐价格不合法");
            }
            if (CollectionUtils.isEmpty(comboDTO.getItems())) {
                throw new ComboBusinessException(MallMessageConstant.COMBO_ITEM_REQUIRED);
            }
        } else if (comboDTO.getPrice() != null && comboDTO.getPrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new ComboBusinessException("组合套餐价格不合法");
        }
        if (comboDTO.getStock() != null && comboDTO.getStock() < 0) {
            throw new ComboBusinessException("组合套餐库存不合法");
        }
    }

    private ProductSku buildDefaultSku(Product product, Integer stock) {
        ProductSku sku = new ProductSku();
        sku.setSpuId(product.getSpuId());
        sku.setName(product.getName());
        sku.setSpecJson(DEFAULT_COMBO_SPEC);
        sku.setPrice(product.getPrice());
        sku.setStock(stock == null ? 0 : stock);
        sku.setImage(product.getImage());
        sku.setStatus(product.getStatus());
        LocalDateTime now = LocalDateTime.now();
        sku.setCreateTime(now);
        sku.setUpdateTime(now);
        return sku;
    }

    private List<ComboItem> buildItems(Long comboSpuId, List<ComboItemDTO> itemDTOList) {
        List<ComboItem> items = new ArrayList<>();
        if (CollectionUtils.isEmpty(itemDTOList)) {
            return items;
        }
        for (ComboItemDTO dto : itemDTOList) {
            if (dto == null || dto.getSkuId() == null) {
                throw new ComboBusinessException(MallMessageConstant.COMBO_ITEM_SKU_NOT_FOUND);
            }
            ProductSku sku = productSkuMapper.getById(dto.getSkuId());
            if (sku == null) {
                throw new ComboBusinessException(MallMessageConstant.COMBO_ITEM_SKU_NOT_FOUND);
            }
            Product component = productMapper.getById(sku.getSpuId());
            if (component == null || !ProductTypeConstant.NORMAL.equals(component.getProductType())) {
                throw new ComboBusinessException("组合套餐内只能包含普通商品 SKU");
            }
            int copies = dto.getCopies() == null ? 1 : dto.getCopies();
            if (copies <= 0) {
                throw new ComboBusinessException("组合明细份数必须大于 0");
            }
            ComboItem item = new ComboItem();
            item.setComboSpuId(comboSpuId);
            item.setSkuId(sku.getSkuId());
            item.setName(StringUtils.hasText(dto.getName()) ? dto.getName() : sku.getName());
            item.setPrice(dto.getPrice() != null ? dto.getPrice() : sku.getPrice());
            item.setCopies(copies);
            items.add(item);
        }
        return items;
    }

    private void validateStatus(Integer status) {
        if (!ProductStatusConstant.ON_SALE.equals(status) && !ProductStatusConstant.OFF_SHELF.equals(status)) {
            throw new ComboBusinessException("组合套餐状态不合法");
        }
    }

    private void safeReindexProduct(Long spuId) {
        if (knowledgeIndexService == null || spuId == null) {
            return;
        }
        try {
            knowledgeIndexService.reindexProduct(spuId);
        } catch (Exception e) {
            log.warn("刷新组合套餐知识库失败（spuId={}）：{}", spuId, e.getMessage());
        }
    }

    private void safeRemoveSkuDocs(List<Long> skuIds) {
        if (knowledgeIndexService == null || CollectionUtils.isEmpty(skuIds)) {
            return;
        }
        try {
            knowledgeIndexService.removeSkuDocs(skuIds);
        } catch (Exception e) {
            log.warn("移除组合套餐知识文档失败（skuIds={}）：{}", skuIds, e.getMessage());
        }
    }
}
