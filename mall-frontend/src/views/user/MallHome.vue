<template>
  <div class="mall-home">
    <section class="hero">
      <div class="page-container hero-inner">
        <div class="hero-copy">
          <span class="pill hero-pill">AI 导购已上线 · 问商品 / 问规则 / 查订单</span>
          <h1>精选好物，<br /><span>一站式</span>安心购齐</h1>
          <p>敏感肌护肤、精品咖啡、数码配件与超值组合，自营品质，模拟支付即时体验。</p>
          <div class="search-box">
            <el-icon class="search-icon"><Search /></el-icon>
            <input
              v-model="keyword"
              type="text"
              placeholder="搜索商品，例如：保湿面霜、咖啡、耳机"
              @keyup.enter="handleSearch"
            />
            <el-button type="primary" class="search-btn" @click="handleSearch">搜索</el-button>
          </div>
          <div class="quick-tags">
            <span>热门搜索：</span>
            <button v-for="tag in hotTags" :key="tag" @click="quickSearch(tag)">{{ tag }}</button>
          </div>
        </div>
        <div class="hero-art">
          <div class="art-card art-card-1">
            <div class="art-emoji">🧴</div>
            <div>
              <strong>敏感肌修护保湿面霜</strong>
              <span>神经酰胺修护 · 敏感肌可用</span>
            </div>
          </div>
          <div class="art-card art-card-2">
            <div class="art-emoji">☕</div>
            <div>
              <strong>冷萃精品挂耳咖啡</strong>
              <span>坚果焦糖风味 · 10 包装</span>
            </div>
          </div>
          <div class="art-bubble">AI 导购 24h 在线</div>
        </div>
      </div>
    </section>

    <div class="page-container main-area">
      <div class="filter-bar page-card">
        <div class="cat-tabs">
          <button :class="['cat-tab', { active: activeCategory === null }]" @click="selectCategory(null)">全部商品</button>
          <button
            v-for="cat in categories"
            :key="cat.id"
            :class="['cat-tab', { active: activeCategory === cat.id }]"
            @click="selectCategory(cat.id)"
          >
            {{ cat.name }}
          </button>
        </div>
        <div class="result-count muted">
          <template v-if="keyword">“{{ keyword }}” 共找到 {{ products.length }} 件商品</template>
          <template v-else>共 {{ products.length }} 件精选商品</template>
        </div>
      </div>

      <div v-if="loading" class="product-grid">
        <el-skeleton v-for="i in 6" :key="i" animated>
          <template #template>
            <div class="skeleton-card">
              <el-skeleton-item variant="image" style="width: 100%; height: 190px" />
              <div style="padding: 14px">
                <el-skeleton-item variant="h3" style="width: 70%" />
                <el-skeleton-item variant="text" style="margin-top: 10px" />
                <el-skeleton-item variant="text" style="width: 45%; margin-top: 10px" />
              </div>
            </div>
          </template>
        </el-skeleton>
      </div>

      <div v-else-if="products.length === 0" class="page-card empty-state">
        <div class="icon">🔍</div>
        <p>没有找到匹配的商品，换个关键词试试，或直接问问 AI 导购。</p>
        <el-button type="primary" plain @click="router.push('/chat')">去问 AI 导购</el-button>
      </div>

      <div v-else class="product-grid">
        <article v-for="product in products" :key="product.spuId" class="product-card" @click="openDetail(product)">
          <div class="product-cover">
            <el-image :src="product.image" fit="cover" lazy>
              <template #error>
                <div class="cover-fallback"><span>{{ product.name.slice(0, 1) }}</span></div>
              </template>
            </el-image>
            <span v-if="product.productType === 2" class="combo-badge">组合套餐</span>
            <span class="cat-badge">{{ product.categoryName || '精选' }}</span>
          </div>
          <div class="product-body">
            <h3>{{ product.name }}</h3>
            <p class="selling">{{ product.sellingPoint || product.description || '自营品质好物' }}</p>
            <div class="product-foot">
              <div>
                <div class="price">{{ formatMoney(product.price) }}<small> 起</small></div>
                <div class="stock muted">库存 {{ totalStock(product) }} 件</div>
              </div>
              <el-button type="primary" round size="small" @click.stop="openDetail(product)">
                选规格
              </el-button>
            </div>
          </div>
        </article>
      </div>

      <template v-if="combos.length">
        <div class="section-title">
          <h2>超值组合套餐</h2>
          <span class="sub">组合更省 · 一次买齐</span>
        </div>
        <div class="combo-grid">
          <article v-for="combo in combos" :key="combo.spuId" class="combo-card page-card">
            <div class="combo-cover">
              <el-image :src="combo.image" fit="cover" lazy>
                <template #error>
                  <div class="cover-fallback"><span>套</span></div>
                </template>
              </el-image>
            </div>
            <div class="combo-info">
              <span class="pill">组合套餐</span>
              <h3>{{ combo.name }}</h3>
              <p class="muted">{{ combo.description }}</p>
              <div class="combo-items">
                <span v-for="item in combo.items.slice(0, 3)" :key="item.skuId">
                  {{ item.productName }} ×{{ item.copies }}
                </span>
              </div>
              <div class="combo-foot">
                <div>
                  <div class="price">{{ formatMoney(combo.price) }}</div>
                  <div class="stock muted">套餐库存 {{ combo.stock }} 件</div>
                </div>
                <div class="combo-actions">
                  <el-button text size="small" @click="openComboItems(combo)">查看明细</el-button>
                  <el-button type="primary" round :disabled="!combo.skuId || combo.stock <= 0" @click="quickAdd(combo.skuId, combo.name)">
                    加入购物车
                  </el-button>
                </div>
              </div>
            </div>
          </article>
        </div>
      </template>

      <div class="ai-banner page-card">
        <div>
          <span class="pill">RAG + Function Calling</span>
          <h3>不知道选哪款？让 AI 导购帮你挑</h3>
          <p>基于商品知识库与平台规则回答，支持查订单、查物流、取消订单，回答均带来源标注。</p>
        </div>
        <el-button type="primary" size="large" round @click="router.push('/chat')">
          <el-icon style="margin-right: 6px"><MagicStick /></el-icon>开始对话
        </el-button>
      </div>
    </div>

    <!-- 商品规格选择 -->
    <el-dialog v-model="detailVisible" width="640px" class="product-dialog" destroy-on-close>
      <template #header>
        <div class="dialog-title">{{ selectedProduct?.name || '商品详情' }}</div>
      </template>
      <div v-if="selectedProduct" class="detail-content">
        <div class="detail-top">
          <el-image :src="selectedProduct.image" fit="cover" class="detail-img">
            <template #error>
              <div class="cover-fallback"><span>{{ selectedProduct.name.slice(0, 1) }}</span></div>
            </template>
          </el-image>
          <div class="detail-info">
            <div class="price big">{{ formatMoney(selectedProduct.price) }}<small> 起</small></div>
            <p class="selling">{{ selectedProduct.sellingPoint }}</p>
            <p class="desc muted">{{ selectedProduct.description }}</p>
            <div class="tag-row">
              <span class="pill">{{ selectedProduct.categoryName || '精选' }}</span>
              <span class="pill">库存 {{ totalStock(selectedProduct) }} 件</span>
            </div>
          </div>
        </div>
        <div class="sku-title">选择规格 <span class="muted">（共 {{ selectedProduct.skus.length }} 个 SKU）</span></div>
        <div class="sku-list">
          <button
            v-for="sku in selectedProduct.skus"
            :key="sku.skuId"
            type="button"
            :disabled="sku.stock <= 0 || sku.status !== 1"
            :class="['sku-card', { active: selectedSkuId === sku.skuId, disabled: sku.stock <= 0 || sku.status !== 1 }]"
            @click="selectedSkuId = sku.skuId"
          >
            <div class="sku-name">{{ sku.name }}</div>
            <div class="sku-spec">{{ prettySpec(sku.specJson) }}</div>
            <div class="sku-meta">
              <span class="price">{{ formatMoney(sku.price) }}</span>
              <span class="muted">库存 {{ sku.stock }}</span>
            </div>
          </button>
        </div>
      </div>
      <template #footer>
        <div class="dialog-footer">
          <span class="muted" v-if="selectedSku">已选：{{ selectedSku.name }} · 小计 ¥{{ formatMoney(selectedSku.price) }}</span>
          <el-button @click="detailVisible = false">取消</el-button>
          <el-button
            type="primary"
            :disabled="!selectedSku || selectedSku.stock <= 0"
            :loading="adding"
            @click="addSelectedToCart"
          >
            加入购物车
          </el-button>
        </div>
      </template>
    </el-dialog>

    <!-- 组合套餐明细 -->
    <el-dialog v-model="comboDialogVisible" :title="comboDetailTitle" width="540px">
      <div v-loading="comboLoading">
        <div v-for="item in comboDetailItems" :key="item.skuId" class="combo-item-row">
          <el-image :src="item.image" fit="cover" class="combo-item-img">
            <template #error><div class="cover-fallback small">物</div></template>
          </el-image>
          <div class="combo-item-info">
            <strong>{{ item.productName }}</strong>
            <span class="muted">{{ prettySpec(item.specJson) }}</span>
          </div>
          <div class="combo-item-right">
            <span class="price">{{ formatMoney(item.price) }}</span>
            <span class="muted">×{{ item.copies }}</span>
          </div>
        </div>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { userHttp } from '../../api/http'
import { formatMoney, prettySpec } from '../../utils/format'

const router = useRouter()
const categories = ref([])
const products = ref([])
const combos = ref([])
const activeCategory = ref(null)
const keyword = ref('')
const loading = ref(false)

const detailVisible = ref(false)
const selectedProduct = ref(null)
const selectedSkuId = ref(null)
const adding = ref(false)

const comboDialogVisible = ref(false)
const comboDetailTitle = ref('')
const comboDetailItems = ref([])
const comboLoading = ref(false)

const hotTags = ['敏感肌面霜', '挂耳咖啡', '降噪耳机', '组合套餐']

const selectedSku = computed(() => {
  if (!selectedProduct.value) return null
  return selectedProduct.value.skus.find((s) => s.skuId === selectedSkuId.value) || null
})

function totalStock(product) {
  return (product.skus || []).reduce((sum, sku) => sum + (sku.status === 1 ? Number(sku.stock || 0) : 0), 0)
}

async function loadCategories() {
  try {
    categories.value = await userHttp.get('/user/category/list', { params: { type: 1 } })
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function fetchProducts() {
  loading.value = true
  try {
    const kw = keyword.value.trim()
    if (kw) {
      const params = { keyword: kw }
      if (activeCategory.value !== null) params.categoryId = activeCategory.value
      products.value = await userHttp.get('/user/product/search', { params })
    } else {
      const params = {}
      if (activeCategory.value !== null) params.categoryId = activeCategory.value
      products.value = await userHttp.get('/user/product/list', { params })
    }
  } catch (e) {
    ElMessage.error(e.message)
    products.value = []
  } finally {
    loading.value = false
  }
}

async function loadCombos() {
  try {
    combos.value = await userHttp.get('/user/combo/list')
  } catch (e) {
    combos.value = []
  }
}

function selectCategory(id) {
  activeCategory.value = id
  keyword.value = ''
  fetchProducts()
}

function handleSearch() {
  fetchProducts()
}

function quickSearch(tag) {
  keyword.value = tag
  fetchProducts()
}

function openDetail(product) {
  selectedProduct.value = product
  const available = (product.skus || []).find((s) => s.status === 1 && s.stock > 0) || (product.skus || [])[0]
  selectedSkuId.value = available ? available.skuId : null
  detailVisible.value = true
}

async function addSelectedToCart() {
  if (!selectedSku.value) return
  adding.value = true
  try {
    await userHttp.post('/user/shoppingCart/add', { skuId: selectedSku.value.skuId })
    ElMessage.success(`已加入购物车：${selectedProduct.value.name}`)
    detailVisible.value = false
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    adding.value = false
  }
}

async function quickAdd(skuId, name) {
  if (!skuId) return
  try {
    await userHttp.post('/user/shoppingCart/add', { skuId })
    ElMessage.success(`已加入购物车：${name}`)
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function openComboItems(combo) {
  comboDetailTitle.value = `${combo.name} · 组合明细`
  comboDialogVisible.value = true
  comboLoading.value = true
  comboDetailItems.value = []
  try {
    comboDetailItems.value = await userHttp.get(`/user/combo/items/${combo.spuId}`)
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    comboLoading.value = false
  }
}

onMounted(() => {
  loadCategories()
  fetchProducts()
  loadCombos()
})
</script>

<style scoped>
.hero {
  background:
    radial-gradient(circle at 85% 20%, rgba(255, 184, 139, 0.45), transparent 38%),
    linear-gradient(125deg, #fff7f2 0%, #f2fbf9 100%);
  border-bottom: 1px solid #f0ece8;
}
.hero-inner {
  display: grid;
  grid-template-columns: 1.15fr 0.85fr;
  gap: 36px;
  padding: 48px 0 44px;
  align-items: center;
}
.hero-pill {
  margin-bottom: 16px;
  background: #fff;
  box-shadow: 0 6px 18px rgba(255, 107, 53, 0.14);
}
.hero-copy h1 {
  margin: 0 0 14px;
  font-size: 42px;
  line-height: 1.2;
  letter-spacing: -0.03em;
  color: #182130;
}
.hero-copy h1 span {
  color: var(--brand);
}
.hero-copy > p {
  margin: 0 0 24px;
  color: #5b6472;
  line-height: 1.8;
  font-size: 15px;
  max-width: 520px;
}
.search-box {
  display: flex;
  align-items: center;
  background: #fff;
  border-radius: 16px;
  padding: 6px 6px 6px 16px;
  box-shadow: 0 14px 34px rgba(17, 24, 39, 0.08);
  max-width: 540px;
}
.search-icon {
  color: #9ca3af;
  font-size: 18px;
}
.search-box input {
  flex: 1;
  border: none;
  outline: none;
  font-size: 15px;
  padding: 10px 12px;
  background: transparent;
  color: var(--ink);
}
.search-btn {
  height: 42px;
  padding: 0 24px;
  border-radius: 12px;
  font-weight: 600;
}
.quick-tags {
  margin-top: 14px;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  font-size: 12.5px;
  color: #8b93a1;
}
.quick-tags button {
  border: none;
  background: rgba(255, 255, 255, 0.8);
  color: #5b6472;
  padding: 5px 10px;
  border-radius: 999px;
  cursor: pointer;
  font-size: 12.5px;
  transition: all 0.18s;
}
.quick-tags button:hover {
  background: var(--brand);
  color: #fff;
}
.hero-art {
  position: relative;
  height: 280px;
  display: none;
}
@media (min-width: 900px) {
  .hero-art {
    display: block;
  }
}
.art-card {
  position: absolute;
  display: flex;
  align-items: center;
  gap: 12px;
  background: rgba(255, 255, 255, 0.92);
  border: 1px solid rgba(255, 255, 255, 0.9);
  box-shadow: 0 18px 40px rgba(17, 24, 39, 0.1);
  border-radius: 18px;
  padding: 14px 18px;
  backdrop-filter: blur(8px);
}
.art-card strong {
  display: block;
  font-size: 14px;
  margin-bottom: 3px;
}
.art-card span {
  font-size: 12px;
  color: #7c8595;
}
.art-emoji {
  font-size: 30px;
  width: 52px;
  height: 52px;
  display: grid;
  place-items: center;
  background: #fff4ee;
  border-radius: 14px;
}
.art-card-1 {
  top: 18px;
  left: 10px;
  transform: rotate(-3deg);
}
.art-card-2 {
  bottom: 26px;
  right: 0;
  transform: rotate(3deg);
}
.art-bubble {
  position: absolute;
  top: 124px;
  right: 48px;
  background: #1f2937;
  color: #fff;
  padding: 9px 16px;
  border-radius: 14px 14px 14px 4px;
  font-size: 12.5px;
  font-weight: 600;
  box-shadow: 0 12px 26px rgba(17, 24, 39, 0.22);
}
.main-area {
  padding-bottom: 20px;
}
.filter-bar {
  margin-top: 22px;
  padding: 14px 18px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  flex-wrap: wrap;
  position: sticky;
  top: 78px;
  z-index: 20;
}
.cat-tabs {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.cat-tab {
  border: none;
  background: transparent;
  padding: 8px 14px;
  border-radius: 10px;
  font-size: 14px;
  color: #4b5563;
  cursor: pointer;
  font-weight: 500;
  transition: all 0.18s;
}
.cat-tab:hover {
  background: #f3f4f6;
}
.cat-tab.active {
  background: var(--brand);
  color: #fff;
  font-weight: 700;
  box-shadow: 0 8px 18px rgba(255, 107, 53, 0.26);
}
.result-count {
  font-size: 12.5px;
}
.product-grid {
  margin-top: 18px;
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 18px;
}
@media (max-width: 1024px) {
  .product-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}
@media (max-width: 760px) {
  .product-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 12px;
  }
  .hero-copy h1 {
    font-size: 30px;
  }
  .filter-bar {
    position: static;
  }
}
@media (max-width: 460px) {
  .product-grid {
    grid-template-columns: 1fr;
  }
}
.skeleton-card {
  background: #fff;
  border-radius: 16px;
  overflow: hidden;
}
.product-card {
  background: #fff;
  border-radius: 16px;
  overflow: hidden;
  box-shadow: 0 6px 20px rgba(17, 24, 39, 0.05);
  cursor: pointer;
  transition: transform 0.2s ease, box-shadow 0.2s ease;
  display: flex;
  flex-direction: column;
}
.product-card:hover {
  transform: translateY(-4px);
  box-shadow: var(--shadow-hover);
}
.product-cover {
  position: relative;
  aspect-ratio: 1 / 1;
  background: #f3f4f6;
  overflow: hidden;
}
.product-cover .el-image,
.combo-cover .el-image,
.detail-img {
  width: 100%;
  height: 100%;
}
.product-cover .el-image :deep(img),
.combo-cover .el-image :deep(img) {
  transition: transform 0.35s ease;
}
.product-card:hover .product-cover .el-image :deep(img) {
  transform: scale(1.05);
}
.cover-fallback {
  width: 100%;
  height: 100%;
  display: grid;
  place-items: center;
  background: linear-gradient(135deg, #ffe7da, #ffd3bf);
  color: #c2410c;
  font-weight: 800;
  font-size: 36px;
}
.cover-fallback.small {
  font-size: 16px;
}
.combo-badge,
.cat-badge {
  position: absolute;
  top: 10px;
  font-size: 11px;
  padding: 4px 8px;
  border-radius: 8px;
  font-weight: 700;
  backdrop-filter: blur(6px);
}
.combo-badge {
  left: 10px;
  background: rgba(15, 118, 110, 0.9);
  color: #fff;
}
.cat-badge {
  right: 10px;
  background: rgba(255, 255, 255, 0.9);
  color: #4b5563;
}
.product-body {
  padding: 14px 14px 16px;
  display: flex;
  flex-direction: column;
  flex: 1;
}
.product-body h3 {
  margin: 0 0 6px;
  font-size: 15px;
  font-weight: 700;
  line-height: 1.4;
  display: -webkit-box;
  -webkit-line-clamp: 1;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.selling {
  margin: 0;
  color: #7c8595;
  font-size: 12.5px;
  line-height: 1.6;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  min-height: 40px;
}
.product-foot {
  margin-top: 12px;
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 8px;
}
.product-foot .price {
  font-size: 19px;
}
.product-foot .price small {
  font-size: 11px;
  font-weight: 500;
  color: #9ca3af;
}
.stock {
  font-size: 11.5px;
  margin-top: 2px;
}
.combo-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 18px;
}
@media (max-width: 780px) {
  .combo-grid {
    grid-template-columns: 1fr;
  }
}
.combo-card {
  display: flex;
  overflow: hidden;
}
.combo-cover {
  width: 190px;
  flex-shrink: 0;
  background: #f3f4f6;
}
@media (max-width: 560px) {
  .combo-cover {
    width: 120px;
  }
}
.combo-info {
  padding: 16px 18px;
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}
.combo-info h3 {
  margin: 8px 0 6px;
  font-size: 17px;
}
.combo-info > p {
  margin: 0 0 10px;
  font-size: 12.5px;
  line-height: 1.65;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.combo-items {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 12px;
}
.combo-items span {
  font-size: 11.5px;
  color: #4b5563;
  background: #f5f6f8;
  border-radius: 7px;
  padding: 3px 7px;
}
.combo-foot {
  margin-top: auto;
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
}
.combo-foot .price {
  font-size: 21px;
}
.combo-actions {
  display: flex;
  align-items: center;
  gap: 4px;
}
.ai-banner {
  margin-top: 28px;
  padding: 24px 28px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  flex-wrap: wrap;
  background: linear-gradient(120deg, #182130 0%, #243b53 60%, #0f5f5a 100%);
  color: #fff;
}
.ai-banner h3 {
  margin: 10px 0 6px;
  font-size: 21px;
}
.ai-banner p {
  margin: 0;
  color: rgba(255, 255, 255, 0.72);
  font-size: 13px;
  line-height: 1.7;
}
.ai-banner .pill {
  background: rgba(255, 255, 255, 0.14);
  color: #ffd2bd;
}
.dialog-title {
  font-size: 17px;
  font-weight: 700;
}
.detail-top {
  display: flex;
  gap: 18px;
}
.detail-img {
  width: 190px;
  height: 190px;
  border-radius: 14px;
  overflow: hidden;
  flex-shrink: 0;
  background: #f3f4f6;
}
.detail-info {
  flex: 1;
  min-width: 0;
}
.detail-info .price.big {
  font-size: 26px;
}
.detail-info .desc {
  font-size: 12.5px;
  line-height: 1.7;
  margin: 8px 0 10px;
}
.tag-row {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.sku-title {
  margin: 20px 0 10px;
  font-weight: 700;
  font-size: 14px;
}
.sku-list {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}
@media (max-width: 560px) {
  .detail-top {
    flex-direction: column;
  }
  .detail-img {
    width: 100%;
    height: 200px;
  }
  .sku-list {
    grid-template-columns: 1fr;
  }
}
.sku-card {
  text-align: left;
  border: 1.5px solid #e5e7eb;
  background: #fff;
  border-radius: 12px;
  padding: 12px 14px;
  cursor: pointer;
  transition: all 0.16s;
}
.sku-card:hover:not(.disabled) {
  border-color: #ffb391;
}
.sku-card.active {
  border-color: var(--brand);
  background: var(--brand-soft);
  box-shadow: 0 8px 18px rgba(255, 107, 53, 0.12);
}
.sku-card.disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.sku-name {
  font-size: 13.5px;
  font-weight: 600;
  margin-bottom: 4px;
}
.sku-spec {
  font-size: 12px;
  color: #6b7280;
  margin-bottom: 8px;
}
.sku-meta {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 12px;
}
.dialog-footer {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
  flex-wrap: wrap;
}
.dialog-footer > span {
  margin-right: auto;
  font-size: 12.5px;
}
.combo-item-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 0;
  border-bottom: 1px dashed #eef0f4;
}
.combo-item-row:last-child {
  border-bottom: none;
}
.combo-item-img {
  width: 56px;
  height: 56px;
  border-radius: 10px;
  overflow: hidden;
  background: #f3f4f6;
  flex-shrink: 0;
}
.combo-item-info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 13px;
}
.combo-item-info .muted {
  font-size: 12px;
}
.combo-item-right {
  text-align: right;
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 12px;
}
</style>
