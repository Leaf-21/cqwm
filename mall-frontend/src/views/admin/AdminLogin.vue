<template>
  <div class="admin-login">
    <div class="admin-login-card">
      <div class="card-left">
        <div class="logo-row">
          <span class="logo-mark">云</span>
          <span>云选商城 · 管理后台</span>
        </div>
        <h1>运营工作台</h1>
        <p>商品与 SKU、组合套餐、订单履约、知识库维护，一站式管理你的自营商城。</p>
        <ul>
          <li>商品 SPU / SKU 双层管理，上下架联动组合套餐</li>
          <li>订单发货、拒单退款、签收完成与库存回补</li>
          <li>规则知识库上传与向量索引一键重建</li>
        </ul>
      </div>
      <div class="card-right">
        <h2>管理员登录</h2>
        <p class="muted">使用后台员工账号登录</p>
        <el-form label-position="top" @submit.prevent="handleLogin">
          <el-form-item label="账号">
            <el-input v-model="form.username" size="large" placeholder="admin" @keyup.enter="handleLogin">
              <template #prefix><el-icon><User /></el-icon></template>
            </el-input>
          </el-form-item>
          <el-form-item label="密码">
            <el-input v-model="form.password" type="password" show-password size="large" placeholder="123456" @keyup.enter="handleLogin">
              <template #prefix><el-icon><Lock /></el-icon></template>
            </el-input>
          </el-form-item>
          <el-button type="primary" size="large" class="login-btn" :loading="loading" @click="handleLogin">
            登录后台
          </el-button>
        </el-form>
        <div class="demo-tip">演示账号：<code>admin</code> / <code>123456</code></div>
        <div class="links">
          <router-link to="/login">← 返回用户端登录</router-link>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { adminHttp } from '../../api/http'
import { setAdminLogin } from '../../stores/auth'

const router = useRouter()
const form = reactive({ username: 'admin', password: '123456' })
const loading = ref(false)

async function handleLogin() {
  if (!form.username.trim() || !form.password) {
    ElMessage.warning('请输入账号和密码')
    return
  }
  loading.value = true
  try {
    const data = await adminHttp.post('/admin/employee/login', {
      username: form.username.trim(),
      password: form.password
    })
    setAdminLogin(data)
    ElMessage.success('登录成功')
    router.replace('/admin/dashboard')
  } catch (e) {
    ElMessage.error(e.message || '登录失败')
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.admin-login {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px 16px;
  background:
    radial-gradient(circle at 18% 80%, rgba(15, 118, 110, 0.28), transparent 36%),
    radial-gradient(circle at 82% 12%, rgba(255, 107, 53, 0.22), transparent 38%),
    #0f172a;
}
.admin-login-card {
  width: min(920px, 100%);
  display: grid;
  grid-template-columns: 1.05fr 0.95fr;
  border-radius: 22px;
  overflow: hidden;
  box-shadow: 0 30px 80px rgba(0, 0, 0, 0.4);
  background: #fff;
}
.card-left {
  padding: 42px 38px;
  color: #fff;
  background: linear-gradient(155deg, #111c31 0%, #1d3347 60%, #0f5f5a 100%);
}
.logo-row {
  display: flex;
  align-items: center;
  gap: 10px;
  font-weight: 700;
  font-size: 15px;
  letter-spacing: 0.03em;
}
.logo-mark {
  width: 34px;
  height: 34px;
  display: grid;
  place-items: center;
  border-radius: 10px;
  background: var(--brand);
  font-weight: 800;
  font-size: 18px;
}
.card-left h1 {
  margin: 46px 0 12px;
  font-size: 32px;
  letter-spacing: -0.02em;
}
.card-left p {
  color: rgba(255, 255, 255, 0.72);
  line-height: 1.8;
  font-size: 14px;
  margin: 0 0 26px;
}
.card-left ul {
  margin: 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 12px;
  font-size: 13.5px;
  color: rgba(255, 255, 255, 0.86);
}
.card-left li {
  padding-left: 18px;
  position: relative;
  line-height: 1.6;
}
.card-left li::before {
  content: '';
  position: absolute;
  left: 0;
  top: 8px;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #ff9d72;
}
.card-right {
  padding: 42px 38px;
  display: flex;
  flex-direction: column;
  justify-content: center;
}
.card-right h2 {
  margin: 0 0 6px;
  font-size: 24px;
}
.card-right > .muted {
  margin: 0 0 22px;
  font-size: 13.5px;
}
.login-btn {
  width: 100%;
  height: 46px;
  font-weight: 600;
  border-radius: 11px;
  margin-top: 6px;
}
.demo-tip {
  margin-top: 18px;
  padding: 10px 12px;
  border-radius: 10px;
  background: #f8fafc;
  color: #64748b;
  font-size: 12.5px;
}
.demo-tip code {
  background: #eef2f7;
  padding: 1px 5px;
  border-radius: 5px;
  color: #334155;
}
.links {
  margin-top: 18px;
  font-size: 13px;
}
.links a {
  color: var(--brand-dark);
  font-weight: 600;
}
@media (max-width: 760px) {
  .admin-login-card {
    grid-template-columns: 1fr;
  }
  .card-left {
    padding: 28px 24px;
  }
  .card-left h1 {
    margin-top: 24px;
    font-size: 24px;
  }
  .card-left ul {
    display: none;
  }
  .card-right {
    padding: 28px 24px;
  }
}
</style>
