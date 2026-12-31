<template>
  <div class="login-page">
    <div class="login-shell">
      <div class="login-visual">
        <div class="glow"></div>
        <div class="brand-line">
          <span class="brand-mark">云</span>
          <span>云选商城</span>
        </div>
        <h1>把好物，交给懂你的 AI 导购</h1>
        <p>自营好物 · 组合优惠 · 智能客服 7×24 小时在线，支持查订单、查物流、取消订单与商品咨询。</p>
        <div class="feature-list">
          <div class="feature"><span>01</span>敏感肌护肤、零食数码一站购齐</div>
          <div class="feature"><span>02</span>商品知识库 + 平台规则库检索增强</div>
          <div class="feature"><span>03</span>真实业务工具调用，订单状态不编造</div>
        </div>
      </div>
      <div class="login-form">
        <div class="form-head">
          <h2>欢迎回来</h2>
          <p>输入登录码即可进入商城（本地模拟登录）</p>
        </div>
        <el-form label-position="top" @submit.prevent="handleLogin">
          <el-form-item label="登录码">
            <el-input
              v-model="code"
              size="large"
              placeholder="例如：demo"
              maxlength="32"
              clearable
              @keyup.enter="handleLogin"
            >
              <template #prefix><el-icon><User /></el-icon></template>
            </el-input>
          </el-form-item>
          <el-button class="submit-btn" type="primary" size="large" :loading="loading" @click="handleLogin">
            进入商城
          </el-button>
        </el-form>
        <div class="tips">
          <p><strong>演示账号：</strong>登录码填 <code>demo</code>，已预置收货地址与演示订单 <code>20250101001</code> / <code>20250101002</code>。</p>
          <p>任意非空登录码都会自动注册新用户，无需密码。</p>
        </div>
        <div class="foot-links">
          <router-link to="/admin/login">进入管理后台 →</router-link>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { userHttp } from '../../api/http'
import { setUserLogin } from '../../stores/auth'

const route = useRoute()
const router = useRouter()
const code = ref('demo')
const loading = ref(false)

async function handleLogin() {
  const value = code.value.trim()
  if (!value) {
    ElMessage.warning('请输入登录码')
    return
  }
  loading.value = true
  try {
    const data = await userHttp.post('/user/user/login', { code: value })
    setUserLogin(data)
    ElMessage.success('登录成功')
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
    router.replace(redirect)
  } catch (e) {
    ElMessage.error(e.message || '登录失败')
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 28px 16px;
  background:
    radial-gradient(circle at 12% 18%, rgba(255, 107, 53, 0.18), transparent 36%),
    radial-gradient(circle at 88% 82%, rgba(15, 118, 110, 0.14), transparent 38%),
    #f6f7fb;
}
.login-shell {
  width: min(1020px, 100%);
  display: grid;
  grid-template-columns: 1.05fr 1fr;
  background: #fff;
  border-radius: 26px;
  overflow: hidden;
  box-shadow: 0 28px 70px rgba(17, 24, 39, 0.14);
}
.login-visual {
  position: relative;
  padding: 46px 42px;
  color: #fff;
  background: linear-gradient(150deg, #1b2436 0%, #27364e 55%, #0f5f5a 100%);
  overflow: hidden;
}
.glow {
  position: absolute;
  width: 320px;
  height: 320px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(255, 107, 53, 0.55), transparent 68%);
  right: -100px;
  top: -100px;
}
.brand-line {
  display: flex;
  align-items: center;
  gap: 10px;
  font-weight: 700;
  font-size: 18px;
  letter-spacing: 0.04em;
  position: relative;
}
.brand-mark {
  width: 34px;
  height: 34px;
  display: grid;
  place-items: center;
  border-radius: 10px;
  background: var(--brand);
  color: #fff;
  font-weight: 800;
}
.login-visual h1 {
  position: relative;
  margin: 54px 0 14px;
  font-size: 32px;
  line-height: 1.3;
  letter-spacing: -0.02em;
}
.login-visual > p {
  position: relative;
  color: rgba(255, 255, 255, 0.76);
  line-height: 1.75;
  margin: 0 0 34px;
  font-size: 14px;
}
.feature-list {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.feature {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 13.5px;
  color: rgba(255, 255, 255, 0.9);
}
.feature span {
  font-size: 11px;
  font-weight: 700;
  color: #ffb08e;
  border: 1px solid rgba(255, 176, 142, 0.45);
  border-radius: 999px;
  padding: 3px 8px;
}
.login-form {
  padding: 46px 42px;
  display: flex;
  flex-direction: column;
  justify-content: center;
}
.form-head h2 {
  margin: 0 0 8px;
  font-size: 26px;
}
.form-head p {
  margin: 0 0 26px;
  color: var(--muted);
  font-size: 14px;
}
.submit-btn {
  width: 100%;
  height: 46px;
  font-size: 16px;
  font-weight: 600;
  border-radius: 12px;
  margin-top: 4px;
}
.tips {
  margin-top: 24px;
  padding: 14px 16px;
  border-radius: 12px;
  background: #f8fafc;
  color: #64748b;
  font-size: 12.5px;
  line-height: 1.8;
}
.tips p {
  margin: 0;
}
.tips code {
  background: #eef2f7;
  padding: 1px 5px;
  border-radius: 5px;
  color: #334155;
}
.foot-links {
  margin-top: 24px;
  display: flex;
  justify-content: flex-end;
  font-size: 13px;
}
.foot-links a {
  color: var(--brand-dark);
  font-weight: 600;
}
@media (max-width: 820px) {
  .login-shell {
    grid-template-columns: 1fr;
  }
  .login-visual {
    padding: 30px 24px;
  }
  .login-visual h1 {
    margin-top: 28px;
    font-size: 25px;
  }
  .feature-list {
    display: none;
  }
  .login-form {
    padding: 30px 24px;
  }
}
</style>
