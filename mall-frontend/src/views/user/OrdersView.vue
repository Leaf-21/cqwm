<template>
  <div class="page-container orders-page">
    <div class="section-title">
      <h2>我的订单</h2>
      <span class="sub">共 {{ total }} 笔订单</span>
    </div>

    <div class="page-card orders-card">
      <el-tabs v-model="activeStatus" @tab-change="onTabChange">
        <el-tab-pane label="全部" name="" />
        <el-tab-pane label="待支付" name="1" />
        <el-tab-pane label="待发货" name="2" />
        <el-tab-pane label="已发货" name="3" />
        <el-tab-pane label="已完成" name="4" />
        <el-tab-pane label="已取消" name="5" />
      </el-tabs>

      <div v-loading="loading" class="order-list">
        <div v-if="!loading && orders.length === 0" class="empty-state">
          <div class="icon">📦</div>
          <p>暂无相关订单</p>
          <el-button type="primary" round @click="router.push('/')">去逛逛</el-button>
        </div>

        <article v-for="order in orders" :key="order.id" class="order-card">
          <div class="order-head">
            <div class="order-no">
              <span class="label">订单号</span>
              <strong>{{ order.number }}</strong>
              <span class="muted time">{{ formatTime(order.orderTime) }}</span>
            </div>
            <el-tag :type="orderStatusType(order.status)" effect="light" round>{{ orderStatusText(order.status) }}</el-tag>
          </div>

          <div class="order-body">
            <div class="order-items">
              <div v-for="detail in order.orderDetailList || []" :key="detail.id" class="order-item">
                <el-image :src="detail.image" fit="cover" class="item-img">
                  <template #error><div class="cover-fallback small">物</div></template>
                </el-image>
                <div class="item-main">
                  <strong>{{ detail.productName }}</strong>
                  <span class="muted">{{ prettySpec(detail.specJson) }} · SKU #{{ detail.skuId }}</span>
                </div>
                <div class="item-price">
                  <span>¥{{ formatMoney(detail.amount) }}</span>
                  <span class="muted">×{{ detail.number }}</span>
                </div>
              </div>
            </div>

            <div class="order-side">
              <div class="amount-line">
                <span class="muted">实付金额</span>
                <b class="price">{{ formatMoney(order.amount) }}</b>
              </div>
              <div class="pay-line muted">{{ payStatusText(order.payStatus) }} · {{ order.consignee || '' }} {{ order.phone || '' }}</div>
              <div v-if="order.shippingCompany || order.trackingNo" class="logistics-mini">
                {{ order.shippingCompany || '模拟快递' }} · {{ order.trackingNo || '暂无单号' }}
              </div>
            </div>
          </div>

          <div class="order-foot">
            <el-button text @click="openDetail(order)">查看详情</el-button>
            <el-button text @click="reorder(order)">再来一单</el-button>
            <template v-if="order.status === 2">
              <el-button plain round @click="remind(order)">提醒发货</el-button>
            </template>
            <template v-if="order.status === 1 || order.status === 2">
              <el-button plain type="danger" round @click="cancelOrder(order)">取消订单</el-button>
            </template>
            <el-button v-if="order.status === 1" type="primary" round @click="pay(order)">去支付</el-button>
          </div>
        </article>
      </div>

      <div v-if="total > pageSize" class="pager">
        <el-pagination
          v-model:current-page="pageNum"
          :page-size="pageSize"
          :total="total"
          layout="prev, pager, next"
          background
          @current-change="fetchOrders"
        />
      </div>
    </div>

    <el-drawer v-model="detailVisible" title="订单详情" size="560px">
      <div v-if="detail" class="detail-drawer">
        <div class="detail-banner">
          <div>
            <span class="muted">订单号</span>
            <strong>{{ detail.number }}</strong>
          </div>
          <el-tag :type="orderStatusType(detail.status)" effect="dark" round>{{ orderStatusText(detail.status) }}</el-tag>
        </div>

        <el-descriptions :column="2" border size="small" class="detail-desc">
          <el-descriptions-item label="实付金额">¥{{ formatMoney(detail.amount) }}</el-descriptions-item>
          <el-descriptions-item label="支付状态">{{ payStatusText(detail.payStatus) }}</el-descriptions-item>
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
          <el-descriptions-item v-if="detail.remark" label="订单备注" :span="2">{{ detail.remark }}</el-descriptions-item>
        </el-descriptions>

        <h4 class="detail-subtitle">商品明细</h4>
        <div class="detail-items">
          <div v-for="item in detail.orderDetailList || []" :key="item.id" class="detail-item">
            <el-image :src="item.image" fit="cover" class="item-img">
              <template #error><div class="cover-fallback small">物</div></template>
            </el-image>
            <div class="item-main">
              <strong>{{ item.productName }}</strong>
              <span class="muted">{{ prettySpec(item.specJson) }} · SKU #{{ item.skuId }}</span>
            </div>
            <div class="item-price">
              <span>¥{{ formatMoney(item.amount) }}</span>
              <span class="muted">×{{ item.number }}</span>
            </div>
          </div>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { userHttp } from '../../api/http'
import { formatMoney, formatTime, orderStatusText, orderStatusType, payStatusText, prettySpec } from '../../utils/format'

const router = useRouter()
const activeStatus = ref('')
const orders = ref([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = 10
const loading = ref(false)

const detailVisible = ref(false)
const detail = ref(null)

async function fetchOrders() {
  loading.value = true
  try {
    const params = { pageNum: pageNum.value, pageSize }
    if (activeStatus.value !== '') params.status = Number(activeStatus.value)
    const data = await userHttp.get('/user/order/historyOrders', { params })
    orders.value = data.records || []
    total.value = Number(data.total || 0)
  } catch (e) {
    ElMessage.error(e.message)
    orders.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function onTabChange() {
  pageNum.value = 1
  fetchOrders()
}

async function pay(order) {
  try {
    await userHttp.put('/user/order/payment', { orderNumber: order.number, payMethod: 1 })
    ElMessage.success('模拟支付成功')
    fetchOrders()
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function cancelOrder(order) {
  try {
    await ElMessageBox.confirm(`确定取消订单 ${order.number} 吗？取消后库存将自动回补。`, '取消订单', {
      type: 'warning',
      confirmButtonText: '确定取消',
      cancelButtonText: '再想想'
    })
    await userHttp.put(`/user/order/cancel/${order.id}`)
    ElMessage.success('订单已取消')
    fetchOrders()
  } catch (e) {
    if (e !== 'cancel' && e !== 'close') ElMessage.error(e.message)
  }
}

async function remind(order) {
  try {
    await userHttp.get(`/user/order/remindShipment/${order.id}`)
    ElMessage.success('已提醒商家发货')
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function reorder(order) {
  try {
    const message = await userHttp.post(`/user/order/repetition/${order.id}`)
    ElMessage.success(message || '已加入购物车')
    router.push('/cart')
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function openDetail(order) {
  detailVisible.value = true
  detail.value = null
  try {
    detail.value = await userHttp.get(`/user/order/orderDetail/${order.id}`)
  } catch (e) {
    ElMessage.error(e.message)
    detailVisible.value = false
  }
}

onMounted(fetchOrders)
</script>

<style scoped>
.orders-page {
  padding-top: 26px;
}
.orders-card {
  padding: 8px 22px 22px;
}
.order-list {
  min-height: 260px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.order-card {
  border: 1px solid #eef0f4;
  border-radius: 14px;
  overflow: hidden;
  transition: box-shadow 0.2s;
}
.order-card:hover {
  box-shadow: 0 10px 26px rgba(17, 24, 39, 0.06);
}
.order-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 16px;
  background: #fafbfc;
  border-bottom: 1px solid #f0f2f5;
  flex-wrap: wrap;
}
.order-no {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  font-size: 13px;
}
.order-no .label {
  color: #9ca3af;
  font-size: 12px;
}
.order-no .time {
  font-size: 12px;
  margin-left: 6px;
}
.order-body {
  padding: 14px 16px;
  display: flex;
  gap: 20px;
}
@media (max-width: 760px) {
  .order-body {
    flex-direction: column;
    gap: 10px;
  }
}
.order-items {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.order-item,
.detail-item {
  display: flex;
  align-items: center;
  gap: 12px;
}
.item-img {
  width: 56px;
  height: 56px;
  border-radius: 10px;
  overflow: hidden;
  background: #f3f4f6;
  flex-shrink: 0;
}
.cover-fallback {
  width: 100%;
  height: 100%;
  display: grid;
  place-items: center;
  background: linear-gradient(135deg, #ffe7da, #ffd3bf);
  color: #c2410c;
  font-weight: 800;
}
.cover-fallback.small {
  font-size: 16px;
}
.item-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.item-main strong {
  font-size: 13.5px;
  font-weight: 600;
}
.item-main .muted {
  font-size: 12px;
}
.item-price {
  text-align: right;
  display: flex;
  flex-direction: column;
  gap: 3px;
  font-size: 13px;
  flex-shrink: 0;
}
.item-price .muted {
  font-size: 12px;
}
.order-side {
  width: 200px;
  flex-shrink: 0;
  border-left: 1px dashed #eef0f4;
  padding-left: 18px;
  display: flex;
  flex-direction: column;
  gap: 6px;
  justify-content: center;
}
@media (max-width: 760px) {
  .order-side {
    width: auto;
    border-left: none;
    padding-left: 0;
    padding-top: 8px;
    border-top: 1px dashed #eef0f4;
  }
}
.amount-line {
  display: flex;
  align-items: baseline;
  gap: 8px;
  font-size: 12.5px;
}
.amount-line .price {
  font-size: 20px;
}
.pay-line {
  font-size: 12px;
}
.logistics-mini {
  font-size: 11.5px;
  color: #0f766e;
  background: #eefaf7;
  padding: 4px 8px;
  border-radius: 7px;
  width: fit-content;
}
.order-foot {
  padding: 10px 16px 14px;
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  flex-wrap: wrap;
  border-top: 1px solid #f5f6f8;
}
.pager {
  display: flex;
  justify-content: center;
  padding-top: 20px;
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
.detail-desc {
  margin-bottom: 16px;
}
.detail-subtitle {
  margin: 12px 0 10px;
  font-size: 14px;
}
.detail-items {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
</style>
