<template>
  <div>
    <div class="status-cards">
      <button
        v-for="tab in statusTabs"
        :key="String(tab.value)"
        :class="['status-card', { active: query.status === tab.value }]"
        @click="selectStatus(tab.value)"
      >
        <span>{{ tab.label }}</span>
        <b>{{ tab.count }}</b>
      </button>
    </div>

    <div class="admin-card">
      <div class="admin-toolbar">
        <el-input v-model="query.number" placeholder="订单号" clearable style="width: 210px" @keyup.enter="search" />
        <el-input v-model="query.phone" placeholder="收货人手机号" clearable style="width: 170px" @keyup.enter="search" />
        <el-button type="primary" :icon="Search" @click="search">查询</el-button>
        <el-button :icon="Refresh" @click="reset">重置</el-button>
        <div class="spacer"></div>
        <el-button :icon="Refresh" circle @click="refreshAll" />
      </div>

      <el-table :data="records" v-loading="loading" stripe style="width: 100%">
        <el-table-column label="订单号 / 时间" min-width="200">
          <template #default="{ row }">
            <div class="order-no">{{ row.number }}</div>
            <span class="muted">{{ formatTime(row.orderTime) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="收货人" width="140">
          <template #default="{ row }">
            <div>{{ row.consignee || row.userName || '-' }}</div>
            <span class="muted">{{ row.phone || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="商品" min-width="210">
          <template #default="{ row }">
            <div class="item-summary">{{ row.orderItems || (row.orderDetailList || []).map(d => d.productName + ' ×' + d.number).join('；') }}</div>
          </template>
        </el-table-column>
        <el-table-column label="实付金额" width="105">
          <template #default="{ row }"><span class="price">¥{{ formatMoney(row.amount) }}</span></template>
        </el-table-column>
        <el-table-column label="订单状态" width="100">
          <template #default="{ row }">
            <el-tag :type="orderStatusType(row.status)" effect="light" round>{{ orderStatusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="支付" width="90">
          <template #default="{ row }">
            <span :class="['pay-badge', 'pay-' + row.payStatus]">{{ payStatusText(row.payStatus) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="物流" min-width="160">
          <template #default="{ row }">
            <template v-if="row.trackingNo">
              <div>{{ row.shippingCompany || '模拟快递' }}</div>
              <span class="muted">{{ row.trackingNo }}</span>
            </template>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="230" fixed="right">
          <template #default="{ row }">
            <el-button text type="primary" size="small" @click="openDetail(row)">详情</el-button>
            <el-button v-if="row.status === 2" text type="success" size="small" @click="openShip(row)">发货</el-button>
            <el-button v-if="row.status === 3" text type="success" size="small" @click="complete(row)">完成</el-button>
            <el-button v-if="row.status === 1 || row.status === 2" text type="warning" size="small" @click="reject(row)">拒单</el-button>
            <el-button v-if="row.status === 1 || row.status === 2" text type="danger" size="small" @click="cancel(row)">取消</el-button>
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

    <el-dialog v-model="shipVisible" title="订单发货" width="460px">
      <el-form label-width="88px">
        <el-form-item label="订单号"><strong>{{ currentOrder?.number }}</strong></el-form-item>
        <el-form-item label="物流公司">
          <el-input v-model="shipForm.shippingCompany" placeholder="如：顺丰速运（留空默认模拟快递）" />
        </el-form-item>
        <el-form-item label="物流单号">
          <el-input v-model="shipForm.trackingNo" placeholder="留空由服务端生成 MOCK 单号" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="shipVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="confirmShip">确认发货</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="detailVisible" title="订单详情" size="600px">
      <div v-if="detail" class="detail-drawer">
        <div class="detail-banner">
          <div>
            <span class="muted">订单号</span>
            <strong>{{ detail.number }}</strong>
          </div>
          <el-tag :type="orderStatusType(detail.status)" effect="dark" round>{{ orderStatusText(detail.status) }}</el-tag>
        </div>
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item label="下单用户">{{ detail.userName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="实付金额">¥{{ formatMoney(detail.amount) }}</el-descriptions-item>
          <el-descriptions-item label="支付状态">{{ payStatusText(detail.payStatus) }}</el-descriptions-item>
          <el-descriptions-item label="支付方式">{{ detail.payMethod === 2 ? '模拟支付宝' : '模拟微信支付' }}</el-descriptions-item>
          <el-descriptions-item label="下单时间">{{ formatTime(detail.orderTime) }}</el-descriptions-item>
          <el-descriptions-item label="支付时间">{{ formatTime(detail.checkoutTime) }}</el-descriptions-item>
          <el-descriptions-item label="收货人">{{ detail.consignee || '-' }}</el-descriptions-item>
          <el-descriptions-item label="手机号">{{ detail.phone || '-' }}</el-descriptions-item>
          <el-descriptions-item label="收货地址" :span="2">{{ detail.address || '-' }}</el-descriptions-item>
          <el-descriptions-item label="物流公司">{{ detail.shippingCompany || '-' }}</el-descriptions-item>
          <el-descriptions-item label="物流单号">{{ detail.trackingNo || '-' }}</el-descriptions-item>
          <el-descriptions-item label="发货时间">{{ formatTime(detail.shippedTime) }}</el-descriptions-item>
          <el-descriptions-item label="签收时间">{{ formatTime(detail.receiveTime) }}</el-descriptions-item>
          <el-descriptions-item v-if="detail.cancelReason || detail.merchantCancelReason" label="取消原因" :span="2">
            {{ detail.cancelReason || detail.merchantCancelReason }}
          </el-descriptions-item>
          <el-descriptions-item v-if="detail.remark" label="买家备注" :span="2">{{ detail.remark }}</el-descriptions-item>
        </el-descriptions>

        <h4 class="detail-subtitle">商品明细</h4>
        <div class="detail-items">
          <div v-for="item in detail.orderDetailList || []" :key="item.id" class="detail-item">
            <el-image :src="item.image" fit="cover" class="item-img">
              <template #error><div class="thumb-fallback">物</div></template>
            </el-image>
            <div class="item-main">
              <strong>{{ item.productName }}</strong>
              <span class="muted">{{ prettySpec(item.specJson) }} · SKU #{{ item.skuId }}</span>
            </div>
            <div class="item-right">
              <span class="price">¥{{ formatMoney(item.amount) }}</span>
              <span class="muted">×{{ item.number }}</span>
            </div>
          </div>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh, Search } from '@element-plus/icons-vue'
import { adminHttp } from '../../api/http'
import { formatMoney, formatTime, orderStatusText, orderStatusType, payStatusText, prettySpec } from '../../utils/format'

const query = reactive({ page: 1, pageSize: 10, number: '', phone: '', status: null })
const records = ref([])
const total = ref(0)
const loading = ref(false)
const stats = ref({})

const shipVisible = ref(false)
const submitting = ref(false)
const currentOrder = ref(null)
const shipForm = reactive({ shippingCompany: '顺丰速运', trackingNo: '' })

const detailVisible = ref(false)
const detail = ref(null)

const statusTabs = computed(() => [
  { label: '全部订单', value: null, count: '—' },
  { label: '待支付', value: 1, count: stats.value.pendingPayment ?? 0 },
  { label: '待发货', value: 2, count: stats.value.pendingShipment ?? 0 },
  { label: '已发货', value: 3, count: stats.value.shipped ?? 0 },
  { label: '已完成', value: 4, count: stats.value.completed ?? 0 }
])

async function loadStats() {
  try {
    stats.value = await adminHttp.get('/admin/order/statistics')
  } catch (e) {
    // ignore
  }
}

async function fetchData() {
  loading.value = true
  try {
    const params = { page: query.page, pageSize: query.pageSize }
    if (query.number.trim()) params.number = query.number.trim()
    if (query.phone.trim()) params.phone = query.phone.trim()
    if (query.status !== null) params.status = query.status
    const data = await adminHttp.get('/admin/order/conditionSearch', { params })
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
  query.number = ''
  query.phone = ''
  query.status = null
  query.page = 1
  refreshAll()
}

function selectStatus(value) {
  query.status = value
  query.page = 1
  fetchData()
}

function refreshAll() {
  loadStats()
  fetchData()
}

function openShip(row) {
  currentOrder.value = row
  shipForm.shippingCompany = '顺丰速运'
  shipForm.trackingNo = ''
  shipVisible.value = true
}

async function confirmShip() {
  submitting.value = true
  try {
    await adminHttp.put(`/admin/order/ship/${currentOrder.value.id}`, {
      shippingCompany: shipForm.shippingCompany.trim(),
      trackingNo: shipForm.trackingNo.trim()
    })
    ElMessage.success('发货成功')
    shipVisible.value = false
    refreshAll()
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    submitting.value = false
  }
}

async function complete(row) {
  try {
    await ElMessageBox.confirm(`确认订单 ${row.number} 已签收完成吗？`, '完成订单', { type: 'success' })
    await adminHttp.put(`/admin/order/complete/${row.id}`)
    ElMessage.success('订单已完成')
    refreshAll()
  } catch (e) {
    if (e !== 'cancel' && e !== 'close') ElMessage.error(e.message)
  }
}

async function reject(row) {
  try {
    const { value } = await ElMessageBox.prompt('请输入拒单/退款原因，订单将取消并回补库存', '拒单', {
      inputPlaceholder: '如：仓库缺货',
      inputValidator: (v) => (v && v.trim() ? true : '请输入原因'),
      type: 'warning'
    })
    await adminHttp.put('/admin/order/reject', { id: row.id, merchantCancelReason: value.trim() })
    ElMessage.success('已拒单并模拟退款')
    refreshAll()
  } catch (e) {
    if (e !== 'cancel' && e !== 'close') ElMessage.error(e.message)
  }
}

async function cancel(row) {
  try {
    const { value } = await ElMessageBox.prompt('请输入取消订单原因', '取消订单', {
      inputPlaceholder: '如：协商一致取消',
      inputValidator: (v) => (v && v.trim() ? true : '请输入原因'),
      type: 'warning'
    })
    await adminHttp.put('/admin/order/cancel', { id: row.id, cancelReason: value.trim() })
    ElMessage.success('订单已取消并回补库存')
    refreshAll()
  } catch (e) {
    if (e !== 'cancel' && e !== 'close') ElMessage.error(e.message)
  }
}

async function openDetail(row) {
  detailVisible.value = true
  detail.value = null
  try {
    detail.value = await adminHttp.get(`/admin/order/details/${row.id}`)
  } catch (e) {
    ElMessage.error(e.message)
    detailVisible.value = false
  }
}

onMounted(refreshAll)
</script>

<style scoped>
.status-cards {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 12px;
  margin-bottom: 16px;
}
@media (max-width: 800px) {
  .status-cards {
    grid-template-columns: repeat(3, 1fr);
  }
}
.status-card {
  background: #fff;
  border: 1px solid #eef0f4;
  border-radius: 12px;
  padding: 12px 14px;
  text-align: left;
  cursor: pointer;
  display: flex;
  flex-direction: column;
  gap: 4px;
  transition: all 0.18s;
}
.status-card span {
  font-size: 12px;
  color: #6b7280;
}
.status-card b {
  font-size: 21px;
  color: #111827;
}
.status-card:hover {
  border-color: #ffd1bd;
}
.status-card.active {
  border-color: var(--brand);
  background: var(--brand-soft);
  box-shadow: 0 8px 20px rgba(255, 107, 53, 0.12);
}
.status-card.active b {
  color: var(--brand-dark);
}
.order-no {
  font-weight: 600;
  font-size: 13px;
}
.muted {
  font-size: 11.5px;
}
.item-summary {
  font-size: 12.5px;
  line-height: 1.55;
  color: #374151;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.pay-badge {
  font-size: 12px;
  padding: 2px 7px;
  border-radius: 6px;
  background: #f1f5f9;
  color: #64748b;
}
.pay-badge.pay-1 {
  background: #ecfdf5;
  color: #047857;
}
.pay-badge.pay-2 {
  background: #fef2f2;
  color: #b91c1c;
}
.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
.detail-banner {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 14px 16px;
  border-radius: 12px;
  background: linear-gradient(110deg, #fff5ef, #f0fbf9);
  margin-bottom: 14px;
}
.detail-banner > div {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.detail-banner .muted {
  font-size: 12px;
}
.detail-banner strong {
  font-size: 17px;
}
.detail-subtitle {
  margin: 16px 0 10px;
  font-size: 14px;
}
.detail-items {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.detail-item {
  display: flex;
  align-items: center;
  gap: 12px;
}
.item-img {
  width: 52px;
  height: 52px;
  border-radius: 10px;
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
}
.item-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}
.item-main strong {
  font-size: 13px;
}
.item-right {
  display: flex;
  flex-direction: column;
  gap: 3px;
  text-align: right;
  font-size: 12.5px;
  flex-shrink: 0;
}
</style>
