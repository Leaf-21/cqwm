<template>
  <div class="admin-card">
    <div class="admin-toolbar">
      <el-input v-model="query.name" placeholder="分类名称" clearable style="width: 200px" @keyup.enter="search" />
      <el-select v-model="query.type" placeholder="分类类型" clearable style="width: 160px" @change="search">
        <el-option label="商品分类" :value="1" />
        <el-option label="组合套餐分类" :value="2" />
      </el-select>
      <el-button type="primary" :icon="Search" @click="search">查询</el-button>
      <el-button :icon="Refresh" @click="reset">重置</el-button>
      <div class="spacer"></div>
      <el-button type="primary" :icon="Plus" @click="openDialog()">新增分类</el-button>
    </div>

    <el-table :data="records" v-loading="loading" stripe style="width: 100%">
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column prop="name" label="分类名称" min-width="150" />
      <el-table-column label="类型" width="140">
        <template #default="{ row }">
          <el-tag :type="row.type === 1 ? 'primary' : 'success'" effect="light" round>
            {{ row.type === 1 ? '商品分类' : '组合套餐分类' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="sort" label="排序" width="90" />
      <el-table-column label="状态" width="110">
        <template #default="{ row }">
          <el-switch
            :model-value="row.status === 1"
            inline-prompt
            active-text="启"
            inactive-text="禁"
            @change="(val) => toggleStatus(row, val)"
          />
        </template>
      </el-table-column>
      <el-table-column prop="updateTime" label="更新时间" min-width="150">
        <template #default="{ row }">{{ formatTime(row.updateTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="170" fixed="right">
        <template #default="{ row }">
          <el-button text type="primary" size="small" @click="openDialog(row)">编辑</el-button>
          <el-popconfirm title="确定删除该分类吗？" @confirm="remove(row)">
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

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑分类' : '新增分类'" width="460px">
      <el-form label-width="84px">
        <el-form-item label="分类类型">
          <el-radio-group v-model="form.type">
            <el-radio-button :value="1">商品分类</el-radio-button>
            <el-radio-button :value="2">组合套餐分类</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="分类名称">
          <el-input v-model="form.name" maxlength="32" placeholder="请输入分类名称" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sort" :min="0" :max="999" />
        </el-form-item>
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
import { formatTime } from '../../utils/format'

const query = reactive({ page: 1, pageSize: 10, name: '', type: null })
const records = ref([])
const total = ref(0)
const loading = ref(false)

const dialogVisible = ref(false)
const saving = ref(false)
const form = reactive({ id: null, type: 1, name: '', sort: 0 })

async function fetchData() {
  loading.value = true
  try {
    const params = { page: query.page, pageSize: query.pageSize }
    if (query.name.trim()) params.name = query.name.trim()
    if (query.type !== null && query.type !== '') params.type = query.type
    const data = await adminHttp.get('/admin/category/page', { params })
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
  query.type = null
  query.page = 1
  fetchData()
}

function openDialog(row) {
  if (row) {
    form.id = row.id
    form.type = row.type
    form.name = row.name
    form.sort = row.sort ?? 0
  } else {
    form.id = null
    form.type = 1
    form.name = ''
    form.sort = 0
  }
  dialogVisible.value = true
}

async function save() {
  if (!form.name.trim()) {
    ElMessage.warning('请输入分类名称')
    return
  }
  saving.value = true
  try {
    if (form.id) {
      await adminHttp.put('/admin/category', { ...form })
    } else {
      await adminHttp.post('/admin/category', { ...form })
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
    await adminHttp.post(`/admin/category/status/${val ? 1 : 0}`, null, { params: { id: row.id } })
    row.status = val ? 1 : 0
    ElMessage.success(val ? '分类已启用' : '分类已禁用')
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function remove(row) {
  try {
    await adminHttp.delete('/admin/category', { params: { id: row.id } })
    ElMessage.success('删除成功')
    if (records.value.length === 1 && query.page > 1) query.page -= 1
    fetchData()
  } catch (e) {
    ElMessage.error(e.message)
  }
}

onMounted(fetchData)
</script>

<style scoped>
.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>
