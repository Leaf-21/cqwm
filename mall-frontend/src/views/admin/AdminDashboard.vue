<template>
  <div class="dashboard" v-loading="loading">
    <div class="dash-top">
      <div>
        <h2>今日经营概览</h2>
        <p class="muted">数据来自实时订单、商品与用户统计（{{ today }}）</p>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="loadAll">刷新数据</el-button>
    </div>

    <div class="stat-grid">
      <div class="stat-card emphasis">
        <div class="stat-icon"><el-icon><Wallet /></el-icon></div>
        <div>
          <span class="stat-label">今日营业额（已完成订单）</span>
          <div class="stat-value">¥{{ formatMoney(business.turnover) }}</div>
          <span class="stat-sub">有效订单 {{ business.validOrderCount || 0 }} 笔</span>
        </div>
      </div>
      <div class="stat-card">
        <div class="stat-icon teal"><el-icon><TrendCharts /></el-icon></div>
        <div>
          <span class="stat-label">订单完成率</span>
          <div class="stat-value">{{ percent(business.orderCompletionRate) }}</div>
          <span class="stat-sub">平均客单价 ¥{{ formatMoney(business.unitPrice) }}</span>
        </div>
      </div>
      <div class="stat-card">
        <div class="stat-icon blue"><el-icon><UserFilled /></el-icon></div>
        <div>
          <span class="stat-label">今日新增用户</span>
          <div class="stat-value">{{ business.newUsers || 0 }}</div>
          <span class="stat-sub">本地模拟登录自动注册</span>
        </div>
      </div>
      <div class="stat-card">
        <div class="stat-icon purple"><el-icon><Goods /></el-icon></div>
        <div>
          <span class="stat-label">在售商品 / 组合</span>
          <div class="stat-value">{{ productOverview.onSale || 0 }} <small>/ {{ comboOverview.onSale || 0 }}</small></div>
          <span class="stat-sub">下架商品 {{ productOverview.offShelf || 0 }} · 下架组合 {{ comboOverview.offShelf || 0 }}</span>
        </div>
      </div>
    </div>

    <div class="dash-grid">
      <section class="admin-card">
        <div class="card-head">
          <h3>订单状态分布</h3>
          <router-link to="/admin/orders" class="link">查看全部订单 →</router-link>
        </div>
        <div class="order-nums">
          <div class="order-num">
            <span>待发货</span>
            <b>{{ orderOverview.waitingOrders || 0 }}</b>
          </div>
          <div class="order-num">
            <span>已发货</span>
            <b>{{ orderOverview.deliveredOrders || 0 }}</b>
          </div>
          <div class="order-num">
            <span>已完成</span>
            <b>{{ orderOverview.completedOrders || 0 }}</b>
          </div>
          <div class="order-num">
            <span>已取消</span>
            <b>{{ orderOverview.cancelledOrders || 0 }}</b>
          </div>
        </div>
        <div class="bar-list">
          <div v-for="row in statusBars" :key="row.label" class="bar-row">
            <span class="bar-label">{{ row.label }}</span>
            <div class="bar-track">
              <div class="bar-fill" :style="{ width: row.width + '%', background: row.color }"></div>
            </div>
            <span class="bar-val">{{ row.value }} 笔</span>
          </div>
        </div>
        <div class="total-line">
          <span class="muted">累计订单</span>
          <strong>{{ orderOverview.allOrders || 0 }} 笔</strong>
        </div>
      </section>

      <section class="admin-card">
        <div class="card-head">
          <h3>近 30 天热销 Top10</h3>
          <span class="muted">按已完成订单商品名称聚合</span>
        </div>
        <div v-if="topSales.length === 0" class="empty-state" style="padding: 26px 8px">
          <div class="icon">🏆</div>
          <p>暂无已完成订单销量数据</p>
        </div>
        <div v-else class="top-list">
          <div v-for="(item, idx) in topSales" :key="item.name + idx" class="top-item">
            <span class="rank" :class="{ top: idx < 3 }">{{ idx + 1 }}</span>
            <span class="top-name">{{ item.name }}</span>
            <div class="top-bar"><div :style="{ width: Math.max(8, (item.number / maxSales) * 100) + '%' }"></div></div>
            <span class="top-count">{{ item.number }} 件</span>
          </div>
        </div>
      </section>
    </div>

    <div class="quick-grid">
      <router-link to="/admin/products" class="quick-card admin-card">
        <span class="quick-icon orange"><el-icon><Goods /></el-icon></span>
        <div>
          <strong>商品与 SKU 管理</strong>
          <span class="muted">新增商品、维护规格库存与上下架</span>
        </div>
      </router-link>
      <router-link to="/admin/combos" class="quick-card admin-card">
        <span class="quick-icon teal"><el-icon><Present /></el-icon></span>
        <div>
          <strong>组合套餐</strong>
          <span class="muted">配置组合明细与套餐库存</span>
        </div>
      </router-link>
      <router-link to="/admin/orders" class="quick-card admin-card">
        <span class="quick-icon blue"><el-icon><List /></el-icon></span>
        <div>
          <strong>订单履约</strong>
          <span class="muted">发货、拒单退款、签收完成</span>
        </div>
      </router-link>
      <router-link to="/admin/knowledge" class="quick-card admin-card">
        <span class="quick-icon purple"><el-icon><Reading /></el-icon></span>
        <div>
          <strong>知识库管理</strong>
          <span class="muted">导入规则文档、重建向量索引</span>
        </div>
      </router-link>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { adminHttp } from '../../api/http'
import { formatMoney } from '../../utils/format'

const loading = ref(false)
const business = ref({})
const orderOverview = ref({})
const productOverview = ref({})
const comboOverview = ref({})
const topSales = ref([])
const today = new Date().toLocaleDateString('zh-CN')

function percent(v) {
  return `${(Number(v || 0) * 100).toFixed(1)}%`
}

const maxSales = computed(() => Math.max(1, ...topSales.value.map((i) => i.number || 0)))

const statusBars = computed(() => {
  const rows = [
    { label: '待发货', value: orderOverview.value.waitingOrders || 0, color: '#ff6b35' },
    { label: '已发货', value: orderOverview.value.deliveredOrders || 0, color: '#3b82f6' },
    { label: '已完成', value: orderOverview.value.completedOrders || 0, color: '#10b981' },
    { label: '已取消', value: orderOverview.value.cancelledOrders || 0, color: '#94a3b8' }
  ]
  const max = Math.max(1, ...rows.map((r) => r.value))
  return rows.map((r) => ({ ...r, width: Math.round((r.value / max) * 100) }))
})

function ymd(date) {
  const y = date.getFullYear()
  const m = String(date.getMonth() + 1).padStart(2, '0')
  const d = String(date.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
}

async function loadAll() {
  loading.value = true
  try {
    const end = new Date()
    const begin = new Date()
    begin.setDate(end.getDate() - 29)
    const [biz, orders, products, combos, top] = await Promise.all([
      adminHttp.get('/admin/workspace/businessData'),
      adminHttp.get('/admin/workspace/overviewOrders'),
      adminHttp.get('/admin/workspace/overviewProducts'),
      adminHttp.get('/admin/workspace/overviewCombos'),
      adminHttp.get('/admin/report/top10', { params: { begin: ymd(begin), end: ymd(end) } })
    ])
    business.value = biz || {}
    orderOverview.value = orders || {}
    productOverview.value = products || {}
    comboOverview.value = combos || {}
    const names = ((top && top.nameList) || '').split(',').filter(Boolean)
    const nums = ((top && top.numberList) || '').split(',').filter(Boolean).map(Number)
    topSales.value = names.map((name, i) => ({ name, number: nums[i] || 0 }))
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

onMounted(loadAll)
</script>

<style scoped>
.dash-top {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 14px;
  margin-bottom: 16px;
  flex-wrap: wrap;
}
.dash-top h2 {
  margin: 0 0 4px;
  font-size: 22px;
}
.dash-top .muted {
  font-size: 12.5px;
  margin: 0;
}
.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
  margin-bottom: 16px;
}
@media (max-width: 1100px) {
  .stat-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
@media (max-width: 560px) {
  .stat-grid {
    grid-template-columns: 1fr;
  }
}
.stat-card {
  background: #fff;
  border-radius: 14px;
  padding: 18px;
  display: flex;
  gap: 14px;
  align-items: flex-start;
  box-shadow: 0 6px 22px rgba(15, 23, 42, 0.05);
  border: 1px solid #f0f2f6;
}
.stat-card.emphasis {
  background: linear-gradient(130deg, #1d2b41, #0f5f5a);
  color: #fff;
  border: none;
}
.stat-card.emphasis .stat-label,
.stat-card.emphasis .stat-sub {
  color: rgba(255, 255, 255, 0.68);
}
.stat-icon {
  width: 42px;
  height: 42px;
  border-radius: 12px;
  display: grid;
  place-items: center;
  font-size: 20px;
  background: #fff1ea;
  color: #e8551c;
  flex-shrink: 0;
}
.stat-card.emphasis .stat-icon {
  background: rgba(255, 255, 255, 0.14);
  color: #ffd0b8;
}
.stat-icon.teal {
  background: #e7f8f5;
  color: #0f766e;
}
.stat-icon.blue {
  background: #eaf2ff;
  color: #2563eb;
}
.stat-icon.purple {
  background: #f1edff;
  color: #6d4aff;
}
.stat-label {
  font-size: 12.5px;
  color: #6b7280;
}
.stat-value {
  font-size: 26px;
  font-weight: 800;
  letter-spacing: -0.02em;
  margin: 3px 0;
  line-height: 1.25;
}
.stat-value small {
  font-size: 14px;
  font-weight: 500;
  opacity: 0.55;
}
.stat-sub {
  font-size: 11.5px;
  color: #9ca3af;
}
.dash-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
  margin-bottom: 16px;
}
@media (max-width: 980px) {
  .dash-grid {
    grid-template-columns: 1fr;
  }
}
.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 14px;
}
.card-head h3 {
  margin: 0;
  font-size: 16px;
}
.card-head .muted {
  font-size: 11.5px;
}
.link {
  font-size: 12.5px;
  color: var(--brand-dark);
  font-weight: 600;
}
.order-nums {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 10px;
  margin-bottom: 16px;
}
.order-num {
  background: #f8fafc;
  border-radius: 11px;
  padding: 11px 10px;
  text-align: center;
}
.order-num span {
  display: block;
  font-size: 11.5px;
  color: #6b7280;
  margin-bottom: 4px;
}
.order-num b {
  font-size: 21px;
}
.bar-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.bar-row {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 12px;
}
.bar-label {
  width: 48px;
  color: #6b7280;
}
.bar-track {
  flex: 1;
  height: 8px;
  border-radius: 999px;
  background: #f1f4f8;
  overflow: hidden;
}
.bar-fill {
  height: 100%;
  border-radius: 999px;
  min-width: 4px;
  transition: width 0.4s ease;
}
.bar-val {
  width: 48px;
  text-align: right;
  color: #374151;
  font-weight: 600;
}
.total-line {
  margin-top: 16px;
  padding-top: 12px;
  border-top: 1px dashed #e5e9f0;
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 13px;
}
.top-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.top-item {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 12.5px;
}
.rank {
  width: 22px;
  height: 22px;
  border-radius: 7px;
  display: grid;
  place-items: center;
  background: #f1f4f8;
  color: #6b7280;
  font-weight: 700;
  font-size: 11.5px;
  flex-shrink: 0;
}
.rank.top {
  background: linear-gradient(135deg, #ff8a5c, #f2541b);
  color: #fff;
}
.top-name {
  width: 150px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: #374151;
}
.top-bar {
  flex: 1;
  height: 7px;
  border-radius: 999px;
  background: #f1f4f8;
  overflow: hidden;
}
.top-bar div {
  height: 100%;
  border-radius: 999px;
  background: linear-gradient(90deg, #ffb08e, #ff6b35);
}
.top-count {
  width: 46px;
  text-align: right;
  font-weight: 600;
  color: #374151;
}
.quick-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
}
@media (max-width: 1000px) {
  .quick-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
@media (max-width: 560px) {
  .quick-grid {
    grid-template-columns: 1fr;
  }
}
.quick-card {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 16px;
  transition: transform 0.18s, box-shadow 0.18s;
}
.quick-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 12px 28px rgba(15, 23, 42, 0.09);
}
.quick-icon {
  width: 38px;
  height: 38px;
  border-radius: 11px;
  display: grid;
  place-items: center;
  font-size: 18px;
  flex-shrink: 0;
}
.quick-icon.orange {
  background: #fff1ea;
  color: #e8551c;
}
.quick-icon.teal {
  background: #e7f8f5;
  color: #0f766e;
}
.quick-icon.blue {
  background: #eaf2ff;
  color: #2563eb;
}
.quick-icon.purple {
  background: #f1edff;
  color: #6d4aff;
}
.quick-card strong {
  display: block;
  font-size: 13.5px;
  margin-bottom: 3px;
}
.quick-card .muted {
  font-size: 11.5px;
}
</style>
