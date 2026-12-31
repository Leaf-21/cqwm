<template>
  <div class="admin-card">
    <div class="admin-toolbar">
      <el-input v-model="query.name" placeholder="商品名称" clearable style="width: 190px" @keyup.enter="search" />
      <el-select v-model="query.categoryId" placeholder="商品分类" clearable style="width: 160px" @change="search">
        <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" />
      </el-select>
      <el-select v-model="query.status" placeholder="状态" clearable style="width: 120px" @change="search">
        <el-option label="上架中" :value="1" />
        <el-option label="已下架" :value="0" />
      </el-select>
      <el-button type="primary" :icon="Search" @click="search">查询</el-button>
      <el-button :icon="Refresh" @click="reset">重置</el-button>
      <div class="spacer"></div>
      <el-button type="primary" :icon="Plus" @click="openCreate">新增商品</el-button>
    </div>

    <el-table :data="records" v-loading="loading" stripe style="width: 100%">
      <el-table-column label="商品" min-width="250">
        <template #default="{ row }">
          <div class="prod-cell">
            <el-image :src="row.image" fit="cover" class="prod-thumb">
              <template #error><div class="thumb-fallback">{{ row.name.slice(0, 1) }}</div></template>
            </el-image>
            <div class="prod-info">
              <strong>{{ row.name }}</strong>
              <span class="muted">{{ row.sellingPoint || row.description || '—' }}</span>
            </div>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="categoryName" label="分类" width="120" />
      <el-table-column label="展示价" width="110">
        <template #default="{ row }"><span class="price">¥{{ formatMoney(row.price) }}</span></template>
      </el-table-column>
      <el-table-column label="SKU / 总库存" width="130">
        <template #default="{ row }">
          <div>{{ (row.skus || []).length }} 个 SKU</div>
          <span class="muted">库存 {{ totalStock(row) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-switch
            :model-value="row.status === 1"
            inline-prompt
            active-text="上架"
            inactive-text="下架"
            @change="(val) => toggleStatus(row, val)"
          />
        </template>
      </el-table-column>
      <el-table-column label="更新时间" width="150">
        <template #default="{ row }">{{ formatTime(row.updateTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="170" fixed="right">
        <template #default="{ row }">
          <el-button text type="primary" size="small" @click="openEdit(row)">编辑</el-button>
          <el-popconfirm title="确定删除该商品及其 SKU 吗？" @confirm="remove(row)">
            <template #reference>
              <el-button text type="danger" size="small">删除</el-button>
            </template>
          </el-popconfirm>
        </template>
      </el-table-column>
    </el-table>

    <div class="pager">
      <el-pagination
        v-model:current-page="query.page"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        background
        @size-change="fetchData"
        @current-change="fetchData"
      />
    </div>

    <el-dialog v-model="dialogVisible" :title="form.spuId ? '编辑商品' : '新增商品'" width="860px" top="5vh" destroy-on-close>
      <el-form label-width="84px">
        <div class="form-grid">
          <el-form-item label="商品名称">
            <el-input v-model="form.name" maxlength="128" placeholder="请输入商品名称" />
          </el-form-item>
          <el-form-item label="商品分类">
            <el-select v-model="form.categoryId" placeholder="选择商品分类" style="width: 100%">
              <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="展示价">
            <el-input-number v-model="form.price" :min="0" :precision="2" :step="1" style="width: 100%" />
          </el-form-item>
          <el-form-item label="状态">
            <el-radio-group v-model="form.status">
              <el-radio-button :value="1">上架</el-radio-button>
              <el-radio-button :value="0">下架</el-radio-button>
            </el-radio-group>
          </el-form-item>
        </div>
        <el-form-item label="商品图片">
          <div class="image-row">
            <el-input v-model="form.image" placeholder="图片 URL，或点击右侧上传" />
            <el-upload :show-file-list="false" :http-request="uploadImage" accept="image/*">
              <el-button :loading="uploading">上传图片</el-button>
            </el-upload>
            <el-image v-if="form.image" :src="form.image" fit="cover" class="image-preview" />
          </div>
        </el-form-item>
        <el-form-item label="卖点">
          <el-input v-model="form.sellingPoint" maxlength="255" placeholder="用于列表展示与 RAG 商品知识库，如：敏感肌可用；神经酰胺修护" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="form.description" type="textarea" :rows="2" maxlength="500" placeholder="商品详细描述，同时作为 RAG 知识源" />
        </el-form-item>

        <div class="sku-header">
          <div>
            <strong>SKU 规格</strong>
            <span class="muted">价格、库存与规格均按 SKU 维护；展示价会自动同步为上架 SKU 最低价</span>
          </div>
          <el-button type="primary" plain size="small" :icon="Plus" @click="addSku">添加 SKU</el-button>
        </div>
        <div class="sku-table">
          <div class="sku-row sku-row-head">
            <span>SKU 名称</span>
            <span>规格 JSON</span>
            <span>价格</span>
            <span>库存</span>
            <span>状态</span>
            <span></span>
          </div>
          <div v-for="(sku, idx) in form.skus" :key="idx" class="sku-row">
            <el-input v-model="sku.name" placeholder="如：面霜 50ml" />
            <el-input v-model="sku.specJson" placeholder='{"规格":"50ml"}' />
            <el-input-number v-model="sku.price" :min="0" :precision="2" :controls="false" style="width: 100%" />
            <el-input-number v-model="sku.stock" :min="0" :precision="0" :controls="false" style="width: 100%" />
            <el-switch v-model="sku.status" :active-value="1" :inactive-value="0" />
            <el-button text type="danger" size="small" @click="removeSku(idx)">移除</el-button>
          </div>
          <div v-if="form.skus.length === 0" class="sku-empty muted">还没有 SKU，点击右上角“添加 SKU”</div>
        </div>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Plus, Refresh, Search } from '@element-plus/icons-vue'
import { adminHttp } from '../../api/http'
import { formatMoney, formatTime } from '../../utils/format'

const categories = ref([])
const query = reactive({ page: 1, pageSize: 10, name: '', categoryId: null, status: null })
const records = ref([])
const total = ref(0)
const loading = ref(false)

const dialogVisible = ref(false)
const saving = ref(false)
const uploading = ref(false)
let pendingDeleteSkuIds = []
const form = reactive({
  spuId: null,
  name: '',
  categoryId: null,
  price: 0,
  image: '',
  description: '',
  sellingPoint: '',
  status: 1,
  skus: []
})

function totalStock(product) {
  return (product.skus || []).reduce((sum, sku) => sum + Number(sku.stock || 0), 0)
}

async function loadCategories() {
  try {
    categories.value = await adminHttp.get('/admin/category/list', { params: { type: 1 } })
  } catch (e) {
    categories.value = []
  }
}

async function fetchData() {
  loading.value = true
  try {
    const params = { page: query.page, pageSize: query.pageSize, productType: 1 }
    if (query.name.trim()) params.name = query.name.trim()
    if (query.categoryId) params.categoryId = query.categoryId
    if (query.status !== null && query.status !== '') params.status = query.status
    const data = await adminHttp.get('/admin/product/page', { params })
    records.value = data.records || []
    total.value = Number(data.total || 0)
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

function search() {
  query.page = 1
  fetchData()
}

function reset() {
  query.name = ''
  query.categoryId = null
  query.status = null
  query.page = 1
  fetchData()
}

function blankSku() {
  return { skuId: null, name: '', specJson: '{"规格":"默认"}', price: 0, stock: 0, status: 1, image: '' }
}

function openCreate() {
  pendingDeleteSkuIds = []
  form.spuId = null
  form.name = ''
  form.categoryId = categories.value[0]?.id || null
  form.price = 0
  form.image = ''
  form.description = ''
  form.sellingPoint = ''
  form.status = 1
  form.skus = [blankSku()]
  dialogVisible.value = true
}

async function openEdit(row) {
  try {
    const detail = await adminHttp.get(`/admin/product/${row.spuId}`)
    pendingDeleteSkuIds = []
    form.spuId = detail.spuId
    form.name = detail.name
    form.categoryId = detail.categoryId
    form.price = Number(detail.price || 0)
    form.image = detail.image || ''
    form.description = detail.description || ''
    form.sellingPoint = detail.sellingPoint || ''
    form.status = detail.status
    form.skus = (detail.skus || []).map((s) => ({
      skuId: s.skuId,
      name: s.name,
      specJson: s.specJson || '{}',
      price: Number(s.price || 0),
      stock: Number(s.stock || 0),
      status: s.status,
      image: s.image || ''
    }))
    dialogVisible.value = true
  } catch (e) {
    ElMessage.error(e.message)
  }
}

function addSku() {
  form.skus.push(blankSku())
}

function removeSku(index) {
  const sku = form.skus[index]
  if (sku.skuId) pendingDeleteSkuIds.push(sku.skuId)
  form.skus.splice(index, 1)
}

async function uploadImage(options) {
  const file = options.file
  const fd = new FormData()
  fd.append('file', file)
  uploading.value = true
  try {
    const url = await adminHttp.post('/admin/common/upload', fd)
    form.image = url
    ElMessage.success('图片上传成功')
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    uploading.value = false
  }
}

async function save() {
  if (!form.name.trim()) {
    ElMessage.warning('请输入商品名称')
    return
  }
  if (!form.categoryId) {
    ElMessage.warning('请选择商品分类')
    return
  }
  if (form.skus.length === 0) {
    ElMessage.warning('至少需要一个 SKU')
    return
  }
  for (const sku of form.skus) {
    if (!sku.name.trim()) {
      ElMessage.warning('SKU 名称不能为空')
      return
    }
    if (sku.price === null || sku.price === undefined || sku.price < 0) {
      ElMessage.warning('SKU 价格不合法')
      return
    }
    if (sku.stock === null || sku.stock === undefined || sku.stock < 0) {
      ElMessage.warning('SKU 库存不合法')
      return
    }
  }
  const payload = {
    name: form.name.trim(),
    categoryId: form.categoryId,
    price: form.price,
    image: form.image,
    description: form.description,
    sellingPoint: form.sellingPoint,
    status: form.status,
    skus: form.skus.map((s) => ({
      skuId: s.skuId || null,
      name: s.name.trim(),
      specJson: (s.specJson || '{}').trim() || '{}',
      price: Number(s.price),
      stock: Number(s.stock),
      image: s.image || form.image,
      status: s.status
    }))
  }
  saving.value = true
  try {
    if (form.spuId) {
      payload.spuId = form.spuId
      await adminHttp.put('/admin/product', payload)
      for (const skuId of pendingDeleteSkuIds) {
        await adminHttp.delete(`/admin/product/sku/${skuId}`)
      }
    } else {
      await adminHttp.post('/admin/product', payload)
    }
    ElMessage.success('保存成功，知识库索引已自动刷新')
    dialogVisible.value = false
    fetchData()
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    saving.value = false
  }
}

async function toggleStatus(row, val) {
  try {
    await adminHttp.post(`/admin/product/status/${val ? 1 : 0}`, null, { params: { spuId: row.spuId } })
    row.status = val ? 1 : 0
    ElMessage.success(val ? '商品已上架' : '商品已下架，相关组合套餐同步下架')
    fetchData()
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function remove(row) {
  try {
    await adminHttp.delete('/admin/product', { params: { ids: row.spuId } })
    ElMessage.success('删除成功')
    fetchData()
  } catch (e) {
    ElMessage.error(e.message)
  }
}

onMounted(() => {
  loadCategories()
  fetchData()
})
</script>

<style scoped>
.prod-cell {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}
.prod-thumb {
  width: 46px;
  height: 46px;
  border-radius: 9px;
  overflow: hidden;
  background: #f3f4f6;
  flex-shrink: 0;
}
.thumb-fallback {
  width: 100%;
  height: 100%;
  display: grid;
  place-items: center;
  background: linear-gradient(135deg, #ffe7da, #ffd3bf);
  color: #c2410c;
  font-weight: 700;
  font-size: 16px;
}
.prod-info {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}
.prod-info strong {
  font-size: 13.5px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.prod-info .muted {
  font-size: 11.5px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 300px;
}
.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
.form-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 0 16px;
}
@media (max-width: 700px) {
  .form-grid {
    grid-template-columns: 1fr;
  }
}
.image-row {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  flex-wrap: wrap;
}
.image-preview {
  width: 54px;
  height: 54px;
  border-radius: 10px;
  overflow: hidden;
  background: #f3f4f6;
}
.sku-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin: 4px 0 10px;
  flex-wrap: wrap;
}
.sku-header strong {
  margin-right: 8px;
  font-size: 14px;
}
.sku-header .muted {
  font-size: 11.5px;
}
.sku-table {
  border: 1px solid #eef0f4;
  border-radius: 12px;
  padding: 8px 10px;
  background: #fafbfc;
}
.sku-row {
  display: grid;
  grid-template-columns: 1.25fr 1.2fr 0.8fr 0.7fr 60px 48px;
  gap: 8px;
  align-items: center;
  padding: 5px 0;
}
.sku-row-head {
  font-size: 12px;
  color: #6b7280;
  padding-bottom: 6px;
}
.sku-empty {
  padding: 18px 0;
  text-align: center;
  font-size: 12.5px;
}
@media (max-width: 760px) {
  .sku-row {
    grid-template-columns: 1fr 1fr;
  }
  .sku-row-head {
    display: none;
  }
}
</style>
