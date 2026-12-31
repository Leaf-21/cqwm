<template>
  <div class="admin-card">
    <div class="admin-toolbar">
      <el-input v-model="query.name" placeholder="组合套餐名称" clearable style="width: 200px" @keyup.enter="search" />
      <el-select v-model="query.categoryId" placeholder="套餐分类" clearable style="width: 160px" @change="search">
        <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" />
      </el-select>
      <el-select v-model="query.status" placeholder="状态" clearable style="width: 120px" @change="search">
        <el-option label="上架中" :value="1" />
        <el-option label="已下架" :value="0" />
      </el-select>
      <el-button type="primary" :icon="Search" @click="search">查询</el-button>
      <el-button :icon="Refresh" @click="reset">重置</el-button>
      <div class="spacer"></div>
      <el-button type="primary" :icon="Plus" @click="openCreate">新增组合套餐</el-button>
    </div>

    <el-table :data="records" v-loading="loading" stripe style="width: 100%">
      <el-table-column label="组合套餐" min-width="260">
        <template #default="{ row }">
          <div class="combo-cell">
            <el-image :src="row.image" fit="cover" class="combo-thumb">
              <template #error><div class="thumb-fallback">套</div></template>
            </el-image>
            <div class="combo-info">
              <strong>{{ row.name }}</strong>
              <span class="muted">{{ row.description || '—' }}</span>
            </div>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="categoryName" label="分类" width="120" />
      <el-table-column label="套餐价" width="110">
        <template #default="{ row }"><span class="price">¥{{ formatMoney(row.price) }}</span></template>
      </el-table-column>
      <el-table-column label="库存 / 默认 SKU" width="140">
        <template #default="{ row }">
          <div>库存 {{ row.stock ?? 0 }}</div>
          <span class="muted">SKU #{{ row.skuId || '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="包含商品" min-width="190">
        <template #default="{ row }">
          <div class="combo-chips">
            <span v-for="item in (row.items || []).slice(0, 2)" :key="item.skuId" class="mini-chip">
              {{ item.productName }} ×{{ item.copies }}
            </span>
            <span v-if="(row.items || []).length > 2" class="muted">+{{ row.items.length - 2 }}</span>
          </div>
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
      <el-table-column label="操作" width="160" fixed="right">
        <template #default="{ row }">
          <el-button text type="primary" size="small" @click="openEdit(row)">编辑</el-button>
          <el-popconfirm title="确定删除该组合套餐吗？" @confirm="remove(row)">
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

    <el-dialog v-model="dialogVisible" :title="form.spuId ? '编辑组合套餐' : '新增组合套餐'" width="760px" top="7vh" destroy-on-close>
      <el-form label-width="92px">
        <div class="form-grid">
          <el-form-item label="套餐名称">
            <el-input v-model="form.name" maxlength="128" placeholder="请输入组合套餐名称" />
          </el-form-item>
          <el-form-item label="套餐分类">
            <el-select v-model="form.categoryId" placeholder="选择组合套餐分类" style="width: 100%">
              <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="套餐价格">
            <el-input-number v-model="form.price" :min="0" :precision="2" :step="1" style="width: 100%" />
          </el-form-item>
          <el-form-item label="套餐库存">
            <el-input-number v-model="form.stock" :min="0" :precision="0" style="width: 100%" />
          </el-form-item>
          <el-form-item label="状态">
            <el-radio-group v-model="form.status">
              <el-radio-button :value="1">上架</el-radio-button>
              <el-radio-button :value="0">下架</el-radio-button>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="套餐图片">
            <div class="image-row">
              <el-input v-model="form.image" placeholder="图片 URL" />
              <el-upload :show-file-list="false" :http-request="uploadImage" accept="image/*">
                <el-button :loading="uploading">上传</el-button>
              </el-upload>
            </div>
          </el-form-item>
        </div>
        <el-form-item label="套餐描述">
          <el-input v-model="form.description" type="textarea" :rows="2" maxlength="500" placeholder="套餐说明，同时作为 RAG 知识源" />
        </el-form-item>

        <div class="item-header">
          <div>
            <strong>组合明细</strong>
            <span class="muted">选择组合内商品 SKU 与份数，至少包含 1 个明细</span>
          </div>
          <el-button type="primary" plain size="small" :icon="Plus" @click="addItem">添加商品</el-button>
        </div>
        <div class="item-table">
          <div class="item-row item-row-head">
            <span>商品 SKU</span>
            <span>份数</span>
            <span></span>
          </div>
          <div v-for="(item, idx) in form.items" :key="idx" class="item-row">
            <el-select v-model="item.skuId" filterable placeholder="搜索并选择上架商品 SKU" style="width: 100%">
              <el-option
                v-for="opt in skuOptions"
                :key="opt.skuId"
                :label="opt.label"
                :value="opt.skuId"
                :disabled="form.items.some((it, i) => i !== idx && it.skuId === opt.skuId)"
              />
            </el-select>
            <el-input-number v-model="item.copies" :min="1" :max="99" :precision="0" style="width: 100%" />
            <el-button text type="danger" size="small" @click="form.items.splice(idx, 1)">移除</el-button>
          </div>
          <div v-if="form.items.length === 0" class="sku-empty muted">还没有组合明细，点击右上角“添加商品”</div>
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
import { formatMoney, prettySpec } from '../../utils/format'

const categories = ref([])
const skuOptions = ref([])
const query = reactive({ page: 1, pageSize: 10, name: '', categoryId: null, status: null })
const records = ref([])
const total = ref(0)
const loading = ref(false)

const dialogVisible = ref(false)
const saving = ref(false)
const uploading = ref(false)
const form = reactive({
  spuId: null,
  name: '',
  categoryId: null,
  price: 0,
  stock: 0,
  status: 1,
  image: '',
  description: '',
  items: []
})

async function loadCategories() {
  try {
    categories.value = await adminHttp.get('/admin/category/list', { params: { type: 2 } })
  } catch (e) {
    categories.value = []
  }
}

async function loadSkuOptions() {
  try {
    const products = await adminHttp.get('/admin/product/list')
    const opts = []
    for (const p of products || []) {
      for (const sku of p.skus || []) {
        opts.push({
          skuId: sku.skuId,
          label: `${p.name} / ${sku.name} · ¥${formatMoney(sku.price)} · 库存 ${sku.stock}`,
          price: sku.price
        })
      }
    }
    skuOptions.value = opts
  } catch (e) {
    skuOptions.value = []
  }
}

async function fetchData() {
  loading.value = true
  try {
    const params = { page: query.page, pageSize: query.pageSize }
    if (query.name.trim()) params.name = query.name.trim()
    if (query.categoryId) params.categoryId = query.categoryId
    if (query.status !== null && query.status !== '') params.status = query.status
    const data = await adminHttp.get('/admin/combo/page', { params })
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

function openCreate() {
  loadSkuOptions()
  form.spuId = null
  form.name = ''
  form.categoryId = categories.value[0]?.id || null
  form.price = 0
  form.stock = 0
  form.status = 1
  form.image = ''
  form.description = ''
  form.items = [{ skuId: null, copies: 1 }]
  dialogVisible.value = true
}

async function openEdit(row) {
  loadSkuOptions()
  try {
    const detail = await adminHttp.get(`/admin/combo/${row.spuId}`)
    form.spuId = detail.spuId
    form.name = detail.name
    form.categoryId = detail.categoryId
    form.price = Number(detail.price || 0)
    form.stock = Number(detail.stock || 0)
    form.status = detail.status
    form.image = detail.image || ''
    form.description = detail.description || ''
    form.items = (detail.items || []).map((it) => ({ skuId: it.skuId, copies: Number(it.copies || 1) }))
    dialogVisible.value = true
  } catch (e) {
    ElMessage.error(e.message)
  }
}

function addItem() {
  form.items.push({ skuId: null, copies: 1 })
}

async function uploadImage(options) {
  const fd = new FormData()
  fd.append('file', options.file)
  uploading.value = true
  try {
    form.image = await adminHttp.post('/admin/common/upload', fd)
    ElMessage.success('图片上传成功')
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    uploading.value = false
  }
}

async function save() {
  if (!form.name.trim()) {
    ElMessage.warning('请输入套餐名称')
    return
  }
  if (!form.categoryId) {
    ElMessage.warning('请选择套餐分类')
    return
  }
  const validItems = form.items.filter((it) => it.skuId)
  if (validItems.length === 0) {
    ElMessage.warning('请至少添加一个组合商品 SKU')
    return
  }
  const payload = {
    name: form.name.trim(),
    categoryId: form.categoryId,
    price: Number(form.price),
    stock: Number(form.stock),
    status: form.status,
    image: form.image,
    description: form.description,
    items: validItems.map((it) => ({ skuId: it.skuId, copies: Number(it.copies || 1) }))
  }
  saving.value = true
  try {
    if (form.spuId) {
      payload.spuId = form.spuId
      await adminHttp.put('/admin/combo', payload)
    } else {
      await adminHttp.post('/admin/combo', payload)
    }
    ElMessage.success('保存成功')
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
    await adminHttp.post(`/admin/combo/status/${val ? 1 : 0}`, null, { params: { spuId: row.spuId } })
    row.status = val ? 1 : 0
    ElMessage.success(val ? '组合套餐已上架' : '组合套餐已下架')
    fetchData()
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function remove(row) {
  try {
    await adminHttp.delete('/admin/combo', { params: { ids: row.spuId } })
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
.combo-cell {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}
.combo-thumb {
  width: 48px;
  height: 48px;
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
  background: linear-gradient(135deg, #d9f5f1, #bdebe4);
  color: #0f766e;
  font-weight: 800;
  font-size: 16px;
}
.combo-info {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}
.combo-info strong {
  font-size: 13.5px;
}
.combo-info .muted {
  font-size: 11.5px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 300px;
}
.combo-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  align-items: center;
}
.mini-chip {
  font-size: 11px;
  background: #f1f5f9;
  color: #475569;
  padding: 2px 6px;
  border-radius: 6px;
  max-width: 180px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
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
@media (max-width: 680px) {
  .form-grid {
    grid-template-columns: 1fr;
  }
}
.image-row {
  display: flex;
  gap: 8px;
  width: 100%;
}
.item-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin: 4px 0 10px;
}
.item-header strong {
  margin-right: 8px;
  font-size: 14px;
}
.item-header .muted {
  font-size: 11.5px;
}
.item-table {
  border: 1px solid #eef0f4;
  border-radius: 12px;
  padding: 8px 10px;
  background: #fafbfc;
  margin-left: 92px;
}
@media (max-width: 680px) {
  .item-table {
    margin-left: 0;
  }
}
.item-row {
  display: grid;
  grid-template-columns: 1fr 110px 48px;
  gap: 8px;
  align-items: center;
  padding: 5px 0;
}
.item-row-head {
  font-size: 12px;
  color: #6b7280;
}
.sku-empty {
  padding: 16px 0;
  text-align: center;
  font-size: 12.5px;
}
</style>
