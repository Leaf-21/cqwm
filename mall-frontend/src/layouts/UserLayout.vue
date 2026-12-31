<template>
  <div class="user-layout">
    <header class="user-header">
      <div class="page-container header-inner">
        <router-link to="/" class="brand">
          <span class="brand-mark">云</span>
          <div>
            <div class="brand-name">云选商城</div>
            <div class="brand-sub">SELF-OPERATED MALL</div>
          </div>
        </router-link>

        <nav class="nav">
          <router-link to="/" class="nav-link" exact-active-class="active">商城首页</router-link>
          <router-link to="/cart" class="nav-link" active-class="active">购物车</router-link>
          <router-link to="/orders" class="nav-link" active-class="active">我的订单</router-link>
          <router-link to="/chat" class="nav-link chat-link" active-class="active">
            <el-icon><MagicStick /></el-icon>
            AI 导购
          </router-link>
        </nav>

        <div class="header-right">
          <div class="user-chip">
            <span class="avatar">{{ (userName || 'U').slice(0, 1).toUpperCase() }}</span>
            <span class="user-name">{{ userName }}</span>
          </div>
          <el-button text size="small" @click="logout">退出</el-button>
          <router-link to="/admin/dashboard" class="admin-link">管理后台</router-link>
        </div>
      </div>
    </header>

    <main class="user-main">
      <router-view />
    </main>

    <footer class="user-footer">
      <div class="page-container footer-inner">
        <span>云选商城 · 单商户自营商城 + RAG 智能导购</span>
        <span>模拟支付 · 演示环境 · Spring Boot 2.7.3 + Vue 3</span>
      </div>
    </footer>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { auth, clearUser } from '../stores/auth'

const router = useRouter()
const userName = computed(() => {
  const info = auth.userInfo || {}
  return info.name || (info.openid || '用户').replace(/^mock_/, '')
})

function logout() {
  clearUser()
  router.replace('/login')
}
</script>

<style scoped>
.user-layout {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
}
.user-header {
  position: sticky;
  top: 0;
  z-index: 30;
  background: rgba(255, 255, 255, 0.92);
  backdrop-filter: blur(14px);
  border-bottom: 1px solid var(--line);
}
.header-inner {
  height: 68px;
  display: flex;
  align-items: center;
  gap: 28px;
}
.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
}
.brand-mark {
  width: 38px;
  height: 38px;
  display: grid;
  place-items: center;
  border-radius: 12px;
  background: linear-gradient(135deg, #ff7a45, #f2541b);
  color: #fff;
  font-weight: 800;
  font-size: 19px;
  box-shadow: 0 8px 18px rgba(255, 107, 53, 0.32);
}
.brand-name {
  font-size: 18px;
  font-weight: 800;
  letter-spacing: 0.02em;
  line-height: 1.1;
}
.brand-sub {
  font-size: 9px;
  letter-spacing: 0.16em;
  color: #9ca3af;
  margin-top: 3px;
}
.nav {
  display: flex;
  align-items: center;
  gap: 4px;
  flex: 1;
}
.nav-link {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 8px 14px;
  border-radius: 10px;
  font-size: 14px;
  color: #4b5563;
  font-weight: 500;
  transition: all 0.18s ease;
}
.nav-link:hover {
  background: #f3f4f6;
  color: var(--ink);
}
.nav-link.active {
  background: var(--brand-soft);
  color: var(--brand-dark);
  font-weight: 700;
}
.chat-link.active {
  background: #e7f6f3;
  color: var(--teal);
}
.header-right {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
}
.user-chip {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 4px 10px 4px 4px;
  border-radius: 999px;
  background: #f6f7f9;
}
.avatar {
  width: 28px;
  height: 28px;
  display: grid;
  place-items: center;
  border-radius: 50%;
  background: #1f2937;
  color: #fff;
  font-size: 12px;
  font-weight: 700;
}
.user-name {
  font-size: 13px;
  font-weight: 600;
}
.admin-link {
  font-size: 12.5px;
  color: #6b7280;
  border: 1px solid #e5e7eb;
  padding: 6px 10px;
  border-radius: 9px;
  transition: all 0.18s;
}
.admin-link:hover {
  color: var(--brand-dark);
  border-color: #ffd1bd;
  background: var(--brand-soft);
}
.user-main {
  flex: 1;
}
.user-footer {
  margin-top: 44px;
  border-top: 1px solid var(--line);
  background: #fff;
}
.footer-inner {
  padding: 20px 0;
  display: flex;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  color: #9ca3af;
  font-size: 12px;
}
@media (max-width: 900px) {
  .header-inner {
    height: auto;
    padding: 10px 0;
    flex-wrap: wrap;
    gap: 10px 16px;
  }
  .nav {
    order: 3;
    flex-basis: 100%;
    overflow-x: auto;
  }
  .header-right {
    margin-left: auto;
  }
  .brand-sub,
  .user-name {
    display: none;
  }
}
</style>
