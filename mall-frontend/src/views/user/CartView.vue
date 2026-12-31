<template>
  <div class="page-container cart-page">
    <div class="section-title">
      <h2>购物车</h2>
      <span class="sub">共 {{ totalCount }} 件商品</span>
    </div>

    <div v-loading="loading" class="cart-layout">
      <div class="cart-main page-card">
        <template v-if="cart.length === 0">
          <div class="empty-state">
            <div class="icon">🛒</div>
            <p>购物车还是空的，去挑几件好物吧</p>
            <el-button type="primary" round @click="router.push('/')">去逛逛</el-button>
          </div>
        </template>
        <template v-else>
          <div class="cart-head">
            <span>商品信息</span>
            <span>单价</span>
            <span>数量</span>
            <span>小计</span>
            <span></span>
          </div>
          <div v-for="item in cart" :key="item.id" class="cart-row">
            <div class="cart-product">
              <el-image :src="item.image" fit="cover" class="cart-img">
                <template #error><div class="cover-fallback small">物</div></template>
              </el-image>
              <div class="cart-info">
                <strong>{{ item.name }}</strong>
                <span class="muted">{{ prettySpec(item.specJson) }}</span>
                <span class="muted sku-id">SKU #{{ item.skuId }}</span>
              </div>
            </div>
            <div class="unit-price">¥{{ formatMoney(item.amount / item.number) }}</div>
            <div class="qty">
              <el-button circle size="small" :icon="Minus" @click="changeQty(item, -1)" />
              <span class="qty-num">{{ item.number }}</span>
              <el-button circle size="small" :icon="Plus" @click="changeQty(item, 1)" />
            </div>
            <div class="subtotal price">{{ formatMoney(item.amount) }}</div>
            <el-button text type="danger" size="small" @click="removeItem(item)">删除</el-button>
          </div>
        </template>
      </div>

      <aside class="checkout page-card">
        <h3>订单结算</h3>
        <div class="block">
          <div class="block-title">
            <span>收货地址</span>
            <el-button text type="primary" size="small" @click="openAddressDialog">+ 新增地址</el-button>
          </div>
          <el-select v-if="addresses.length" v-model="addressId" placeholder="请选择收货地址" style="width: 100%">
            <el-option
              v-for="addr in addresses"
              :key="addr.id"
              :value="addr.id"
              :label="`${addr.consignee} ${addr.phone} · ${fullAddress(addr)}`"
            />
          </el-select>
          <div v-else class="no-address">
            暂无收货地址，请先新增地址
          </div>
        </div>

        <div class="block">
          <div class="block-title"><span>配送方式</span></div>
          <el-radio-group v-model="shippingType">
            <el-radio-button :value="1">立即发货</el-radio-button>
            <el-radio-button :value="0">预约发货</el-radio-button>
          </el-radio-group>
        </div>

        <div class="block">
          <div class="block-title"><span>订单备注</span></div>
          <el-input v-model="remark" type="textarea" :rows="2" maxlength="120" placeholder="选填，如：请尽快发货" />
        </div>

        <div class="summary">
          <div><span>商品件数</span><b>{{ totalCount }} 件</b></div>
          <div><span>商品金额</span><b>¥{{ formatMoney(totalAmount) }}</b></div>
          <div><span>运费</span><b>{{ shippingFee > 0 ? '¥' + formatMoney(shippingFee) : '包邮' }}</b></div>
          <div class="total-row"><span>应付合计</span><b class="price">{{ formatMoney(totalAmount + shippingFee) }}</b></div>
        </div>

        <el-button
          type="primary"
          size="large"
          class="checkout-btn"
          :disabled="cart.length === 0 || !addressId"
          :loading="submitting"
          @click="submitOrder"
        >
          提交订单并模拟支付
        </el-button>
        <el-button text class="clear-btn" @click="cleanCart">清空购物车</el-button>
      </aside>
    </div>

    <el-dialog v-model="addressDialog" title="新增收货地址" width="500px">
      <el-form label-width="84px">
        <el-form-item label="收货人"><el-input v-model="addressForm.consignee" placeholder="请输入收货人姓名" /></el-form-item>
        <el-form-item label="手机号"><el-input v-model="addressForm.phone" maxlength="20" placeholder="请输入手机号" /></el-form-item>
        <el-form-item label="省/市/区">
          <div class="region-row">
            <el-input v-model="addressForm.provinceName" placeholder="省" />
            <el-input v-model="addressForm.cityName" placeholder="市" />
            <el-input v-model="addressForm.districtName" placeholder="区" />
          </div>
        </el-form-item>
        <el-form-item label="详细地址"><el-input v-model="addressForm.detail" placeholder="街道、门牌号等" /></el-form-item>
        <el-form-item label="标签"><el-input v-model="addressForm.label" placeholder="家 / 公司" /></el-form-item>
        <el-form-item label="默认地址">
          <el-switch v-model="addressForm.isDefault" :active-value="1" :inactive-value="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="addressDialog = false">取消</el-button>
        <el-button type="primary" :loading="savingAddress" @click="saveAddress">保存地址</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Minus, Plus } from '@element-plus/icons-vue'
import { userHttp } from '../../api/http'
import { formatMoney, prettySpec } from '../../utils/format'

const router = useRouter()
const cart = ref([])
const addresses = ref([])
const addressId = ref(null)
const remark = ref('')
const shippingType = ref(1)
const loading = ref(false)
const submitting = ref(false)
const shippingFee = 0

const addressDialog = ref(false)
const savingAddress = ref(false)
const addressForm = reactive({
  consignee: '',
  phone: '',
  provinceName: '',
  cityName: '',
  districtName: '',
  detail: '',
  label: '家',
  isDefault: 1
})

const totalCount = computed(() => cart.value.reduce((sum, item) => sum + Number(item.number || 0), 0))
const totalAmount = computed(() => cart.value.reduce((sum, item) => sum + Number(item.amount || 0), 0))

function fullAddress(addr) {
  return `${addr.provinceName || ''}${addr.cityName || ''}${addr.districtName || ''}${addr.detail || ''}`
}

async function loadCart() {
  loading.value = true
  try {
    cart.value = await userHttp.get('/user/shoppingCart/list')
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    loading.value = false
  }
}

async function loadAddresses() {
  try {
    addresses.value = await userHttp.get('/user/addressBook/list')
    if (addresses.value.length && !addressId.value) {
      const def = addresses.value.find((a) => a.isDefault === 1) || addresses.value[0]
      addressId.value = def.id
    }
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function changeQty(item, delta) {
  try {
    if (delta > 0) {
      await userHttp.post('/user/shoppingCart/add', { skuId: item.skuId })
    } else {
      await userHttp.post('/user/shoppingCart/sub', { skuId: item.skuId })
    }
    await loadCart()
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function removeItem(item) {
  const times = Number(item.number || 1)
  try {
    for (let i = 0; i < times; i++) {
      await userHttp.post('/user/shoppingCart/sub', { skuId: item.skuId })
    }
    ElMessage.success('已移除')
    await loadCart()
  } catch (e) {
    ElMessage.error(e.message)
  }
}

async function cleanCart() {
  try {
    await ElMessageBox.confirm('确定清空购物车吗？', '提示', { type: 'warning' })
    await userHttp.delete('/user/shoppingCart/clean')
    cart.value = []
    ElMessage.success('已清空')
  } catch (e) {
    if (e !== 'cancel' && e !== 'close') ElMessage.error(e.message)
  }
}

function openAddressDialog() {
  addressForm.consignee = ''
  addressForm.phone = ''
  addressForm.provinceName = '上海市'
  addressForm.cityName = '上海市'
  addressForm.districtName = '浦东新区'
  addressForm.detail = ''
  addressForm.label = '家'
  addressForm.isDefault = addresses.value.length === 0 ? 1 : 0
  addressDialog.value = true
}

async function saveAddress() {
  if (!addressForm.consignee.trim() || !addressForm.phone.trim() || !addressForm.detail.trim()) {
    ElMessage.warning('请填写收货人、手机号和详细地址')
    return
  }
  savingAddress.value = true
  try {
    await userHttp.post('/user/addressBook', { ...addressForm })
    ElMessage.success('地址已保存')
    addressDialog.value = false
    await loadAddresses()
    const latest = addresses.value[addresses.value.length - 1]
    if (latest) addressId.value = latest.id
  } catch (e) {
    ElMessage.error(e.message)
  } finally {
    savingAddress.value = false
  }
}

async function submitOrder() {
  if (!addressId.value) {
    ElMessage.warning('请选择收货地址')
    return
  }
  submitting.value = true
  let order = null
  try {
    order = await userHttp.post('/user/order/submit', {
      addressBookId: addressId.value,
      payMethod: 1,
      remark: remark.value.trim(),
      shippingType: shippingType.value
    })
    ElMessage.success('订单提交成功')
  } catch (e) {
    ElMessage.error(e.message)
    submitting.value = false
    return
  }
  try {
    await ElMessageBox.confirm(
      `订单 ${order.orderNumber} 已创建，实付 ¥${formatMoney(order.orderAmount)}，是否立即模拟支付？`,
      '订单提交成功',
      { confirmButtonText: '立即支付', cancelButtonText: '稍后支付', type: 'success' }
    )
    await userHttp.put('/user/order/payment', { orderNumber: order.orderNumber, payMethod: 1 })
    ElMessage.success('模拟支付成功')
  } catch (e) {
    if (e !== 'cancel' && e !== 'close') {
      ElMessage.warning(e.message || '支付未完成，可在订单页继续支付')
    }
  } finally {
    submitting.value = false
    router.push('/orders')
  }
}

onMounted(() => {
  loadCart()
  loadAddresses()
})
</script>

<style scoped>
.cart-page {
  padding-top: 26px;
}
.cart-layout {
  display: grid;
  grid-template-columns: 1fr 340px;
  gap: 20px;
  align-items: start;
}
@media (max-width: 920px) {
  .cart-layout {
    grid-template-columns: 1fr;
  }
}
.cart-main {
  padding: 6px 20px;
  min-height: 260px;
}
.cart-head {
  display: grid;
  grid-template-columns: 1fr 100px 130px 100px 50px;
  gap: 10px;
  padding: 14px 0;
  color: #8b93a1;
  font-size: 12.5px;
  border-bottom: 1px solid var(--line);
}
.cart-row {
  display: grid;
  grid-template-columns: 1fr 100px 130px 100px 50px;
  gap: 10px;
  align-items: center;
  padding: 16px 0;
  border-bottom: 1px solid #f3f4f6;
}
.cart-row:last-child {
  border-bottom: none;
}
@media (max-width: 680px) {
  .cart-head {
    display: none;
  }
  .cart-row {
    grid-template-columns: 1fr auto;
    row-gap: 10px;
  }
  .cart-product {
    grid-column: 1 / -1;
  }
  .unit-price {
    display: none;
  }
}
.cart-product {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}
.cart-img {
  width: 72px;
  height: 72px;
  border-radius: 12px;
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
  font-size: 18px;
}
.cart-info {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}
.cart-info strong {
  font-size: 14px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.cart-info .muted {
  font-size: 12px;
}
.sku-id {
  color: #9ca3af;
}
.unit-price {
  color: #6b7280;
  font-size: 13px;
}
.qty {
  display: flex;
  align-items: center;
  gap: 8px;
}
.qty-num {
  min-width: 24px;
  text-align: center;
  font-weight: 600;
}
.subtotal {
  font-size: 15px;
}
.checkout {
  padding: 20px;
  position: sticky;
  top: 86px;
}
.checkout h3 {
  margin: 0 0 16px;
  font-size: 17px;
}
.block {
  margin-bottom: 16px;
}
.block-title {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 13px;
  font-weight: 600;
  margin-bottom: 8px;
  color: #374151;
}
.no-address {
  padding: 10px 12px;
  border-radius: 10px;
  background: #fff7ed;
  color: #c2410c;
  font-size: 12.5px;
}
.summary {
  border-top: 1px dashed var(--line);
  padding-top: 14px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  font-size: 13px;
  color: #4b5563;
}
.summary > div {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.summary b {
  color: #1f2937;
}
.total-row {
  margin-top: 6px;
  font-size: 14px;
}
.total-row .price {
  font-size: 24px;
}
.checkout-btn {
  width: 100%;
  margin-top: 16px;
  height: 46px;
  font-weight: 700;
  border-radius: 12px;
}
.clear-btn {
  width: 100%;
  margin-top: 8px;
  color: #9ca3af;
}
.region-row {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
  width: 100%;
}
</style>
