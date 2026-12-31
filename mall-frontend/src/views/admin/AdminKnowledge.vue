<template>
  <div>
    <div class="kb-banner admin-card">
      <div class="kb-icon"><el-icon><Reading /></el-icon></div>
      <div class="kb-text">
        <h3>RAG 知识库</h3>
        <p>
          商品知识库由上架商品 / 组合套餐的 SKU 自动生成（保存商品或上下架后自动刷新）；规则知识库支持导入
          <code>.md</code> / <code>.txt</code> 文档。切分后的片段经 <code>qwen3.7-text-embedding-flash</code>
          向量化写入 MySQL，并与 BM25 关键词召回做加权 RRF 混合检索。
        </p>
      </div>
      <div class="kb-actions">
        <el-button type="primary" :icon="Upload" @click="openImport">上传规则文档</el-button>
        <el-button plain type="warning" :icon="MagicStick" :loading="rebuilding" @click="rebuild">重建全部索引</el-button>
      </div>
    </div>

    <div class="admin-card" style="margin-top: 16px">
      <div class="admin-toolbar">
        <el-select v-model="query.domain" placeholder="知识域" clearable style="width: 150px" @change="search">
          <el-option label="商品知识库" value="product" />
          <el-option label="规则知识库" value="rule" />
        </el-select>
        <el-input v-model="query.keyword" placeholder="文档标题" clearable style="width: 220px" @keyup.enter="search" />
        <el-button type="primary" :icon="Search" @click="search">查询</el-button>
        <el-button :icon="Refresh" @click="reset">重置</el-button>
        <div class="spacer"></div>
        <span class="muted summary-text">当前共 {{ total }} 篇文档</span>
      </div>

      <el-table :data="records" v-loading="loading" stripe style="width: 100%">
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="title" label="文档标题" min-width="220" />
        <el-table-column label="知识域" width="120">
          <template #default="{ row }">
            <el-tag :type="row.domain === 'product' ? 'primary' : 'success'" effect="light" round>
              {{ row.domain === 'product' ? '商品知识' : '规则文档' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="来源" min-width="180">
          <template #default="{ row }">
            <span v-if="row.domain === 'product'">SKU #{{ row.sourceId }}</span>
            <span v-else>{{ row.sourceType }}</span>
          </template>
        </el-table-column>
        <el-table-column label="片段数" width="90">
          <template #default="{ row }">
            <el-tag type="info" effect="plain" round>{{ row.chunkCount }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" effect="plain" round>
              {{ row.status === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="更新时间" width="160">
          <template #default="{ row }">{{ formatTime(row.updateTime || row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <el-popconfirm title="删除文档会同时删除片段与向量，确定吗？" @confirm="remove(row)">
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
    </div>

    <el-dialog v-model="importVisible" title="导入规则文档（Markdown / TXT）" width="520px">
      <el-form label-width="84px">
        <el-form-item label="文档标题">
          <el-input v-model="importForm.title" placeholder="选填，默认取文件名" maxlength="120" />
        </el-form-item>
        <el-form-item label="选择文件">
          <el-upload
            ref="uploadRef"
            drag
            :auto-upload="false"
            :limit="1"
            accept=".md,.txt"
            :on-change="onFileChange"
            :on-remove="onFileRemove"
            :on-exceed="onExceed"
          >
            <el-icon class="el-icon--upload"><UploadFilled /></el-icon>
            <div class="el-upload__text">拖拽文件到此处，或 <em>点击选择</em></div>
            <template #tip>
              <div class="el-upload__tip">仅支持 UTF-8 编码的 .md / .txt 文件，建议按 Markdown 标题分节</div>
            </template>
          </el-upload>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="importVisible = false">取消</el-button>
        <el-button type="primary" :loading="importing" :disabled="!importFile" @click="submitImport">开始导入并向量化</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { MagicStick, Refresh, Search, Upload } from '@element-plus/icons-vue'
import { adminHttp } from '../../api/http'
import { formatTime } from '../../utils/format'

const query = reactive({ domain: '', keyword: '', page: 1, pageSize: 10 })
const records = ref([])
const total = ref(0)
const loading = ref(false)
const rebuilding = ref(false)

const importVisible = ref(false)
const importing = ref(false)
const importFile = ref(null)
const uploadRef = ref(null)
const importForm = reactive({ title: '' })

async function fetchData() {
  loading.value = true
  try {
    const params = { page: query.page, pageSize: query.pageSize }
    if (query.domain) params.domain = query.domain
    if (query.keyword.trim()) params.keyword = query.keyword.trim()
    const data = await adminHttp.get('/admin/knowledge/page', { params })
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
  query.domain = ''
  query.keyword = ''
  query.page = 1
  fetchData()
}

function openImport() {
  importForm.title = ''
  importFile.value = null
  if (uploadRef.value) uploadRef.value.clearFiles()
  importVisible.value = true
}

function onFileChange(uploadFile) {
  importFile.value = uploadFile.raw
}

function onFileRemove() {
  importFile.value = null
}

function onExceed(files) {
  if (uploadRef.value) {
    uploadRef.value.clearFiles()
    const file = files[0]
    uploadRef.value.handleStart(file)
    importFile.value = file
  }
}

async function submitImport() {
  if (!importFile.value) {
    ElMessage.warning('请选择规则文档')
    return
  }
  const fd = new FormData()
  fd.append('file', importFile.value)
  if (importForm.title.trim()) fd.append('title', importForm.title.trim())
  importing.value = true
  try {
    const result = await adminHttp.post('/admin/knowledge/import', fd)
    ElMessage.success(`导入成功：《${result.title}》，生成 ${result.chunkCount} 个知识片段`)
    importVisible.value = false
    fetchData()
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    importing.value = false
  }
}

async function remove(row) {
  try {
    await adminHttp.delete(`/admin/knowledge/${row.id}`)
    ElMessage.success('文档及向量已删除')
    fetchData()
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function rebuild() {
  try {
    await ElMessageBox.confirm(
      '将重新切分并向量化全部规则文档与上架商品 SKU（调用真实 Embedding 接口，约需数秒），是否继续？',
      '重建全部索引',
      { type: 'warning', confirmButtonText: '开始重建' }
    )
    rebuilding.value = true
    const result = await adminHttp.post('/admin/knowledge/rebuild')
    ElMessage.success(`重建完成：规则文档 ${result.ruleDocs} 篇，商品文档 ${result.productDocs} 篇，模型 ${result.embeddingModel || '-'}`)
    fetchData()
  } catch (e) {
    if (e !== 'cancel' && e !== 'close') ElMessage.error(e.message)
  } finally {
    rebuilding.value = false
  }
}

onMounted(fetchData)
</script>

<style scoped>
.kb-banner {
  display: flex;
  align-items: center;
  gap: 16px;
  flex-wrap: wrap;
  background: linear-gradient(115deg, #ffffff 0%, #f4fbfa 100%);
}
.kb-icon {
  width: 46px;
  height: 46px;
  border-radius: 13px;
  display: grid;
  place-items: center;
  font-size: 22px;
  color: #0f766e;
  background: #e6f8f5;
  flex-shrink: 0;
}
.kb-text {
  flex: 1;
  min-width: 260px;
}
.kb-text h3 {
  margin: 0 0 4px;
  font-size: 16px;
}
.kb-text p {
  margin: 0;
  font-size: 12.5px;
  color: #6b7280;
  line-height: 1.7;
}
.kb-text code {
  background: #eef2f7;
  padding: 1px 5px;
  border-radius: 5px;
  color: #334155;
  font-size: 11.5px;
}
.kb-actions {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.summary-text {
  font-size: 12px;
}
.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>
