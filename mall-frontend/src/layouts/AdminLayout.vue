<template>
  <div class="admin-layout">
    <aside class="sidebar">
      <div class="side-brand">
        <span class="brand-mark">云</span>
        <div>
          <strong>云选商城</strong>
          <span>管理后台</span>
        </div>
      </div>
      <nav class="side-nav">
        <router-link v-for="item in menus" :key="item.path" :to="item.path" class="side-link" active-class="active">
          <el-icon><component :is="item.icon" /></el-icon>
          <span>{{ item.label }}</span>
        </router-link>
      </nav>
      <div class="side-foot">
        <router-link to="/" class="back-mall">
          <el-icon><Shop /></el-icon>
          返回商城前台
        </router-link>
      </div>
    </aside>

    <div class="admin-main">
      <header class="admin-topbar">
        <div>
          <h1>{{ currentTitle }}</h1>
          <span class="muted">云选商城 · 单商户自营商城运营后台</span>
        </div>
        <div class="topbar-right">
          <el-tag type="success" effect="plain" round>服务运行中</el-tag>
          <div class="admin-chip">
            <span class="admin-avatar">{{ (adminName || 'A').slice(0, 1).toUpperCase() }}</span>
            <span>{{ adminName }}</span>
          </div>
          <el-button text size="small" @click="logout">退出登录</el-button>
        </div>
      </header>
      <div class="admin-content">
        <router-view />
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { auth, clearAdmin } from '../stores/auth'

const route = useRoute()
const router = useRouter()

const menus = [
  { path: '/admin/dashboard', label: '数据看板', icon: 'DataAnalysis' },
  { path: '/admin/categories', label: '分类管理', icon: 'CollectionTag' },
  { path: '/admin/products', label: '商品管理', icon: 'Goods' },
  { path: '/admin/combos', label: '组合套餐', icon: 'Present' },
  { path: '/admin/orders', label: '订单管理', icon: 'List' },
  { path: '/admin/knowledge', label: '知识库管理', icon: 'Reading' }
]

const adminName = computed(() => (auth.adminInfo && (auth.adminInfo.name || auth.adminInfo.userName)) || '管理员')
const currentTitle = computed(() => route.meta.title || '管理后台')

function logout() {
  clearAdmin()
  router.replace('/admin/login')
}
</script>

<style scoped>
.admin-layout {
  display: flex;
  min-height: 100vh;
  background: #f4f6fa;
}
.sidebar {
  width: 220px;
  flex-shrink: 0;
  background: #111c31;
  color: #cbd5e1;
  display: flex;
  flex-direction: column;
  position: sticky;
  top: 0;
  height: 100vh;
}
.side-brand {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 20px 18px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.07);
}
.brand-mark {
  width: 36px;
  height: 36px;
  display: grid;
  place-items: center;
  border-radius: 11px;
  background: linear-gradient(135deg, #ff7a45, #f2541b);
  color: #fff;
  font-weight: 800;
  font-size: 18px;
}
.side-brand strong {
  display: block;
  color: #fff;
  font-size: 15px;
  letter-spacing: 0.02em;
}
.side-brand span {
  display: block;
  font-size: 11px;
  color: #8492a8;
  margin-top: 2px;
}
.side-nav {
  flex: 1;
  padding: 14px 10px;
  display: flex;
  flex-direction: column;
  gap: 4px;
  overflow-y: auto;
}
.side-link {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 11px 13px;
  border-radius: 10px;
  font-size: 14px;
  color: #a9b6c9;
  transition: all 0.18s;
}
.side-link:hover {
  background: rgba(255, 255, 255, 0.06);
  color: #fff;
}
.side-link.active {
  background: linear-gradient(100deg, rgba(255, 107, 53, 0.95), rgba(255, 132, 82, 0.9));
  color: #fff;
  font-weight: 600;
  box-shadow: 0 8px 20px rgba(255, 107, 53, 0.28);
}
.side-link .el-icon {
  font-size: 17px;
}
.side-foot {
  padding: 14px 12px;
  border-top: 1px solid rgba(255, 255, 255, 0.07);
}
.back-mall {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: #9fb0c7;
  padding: 9px 10px;
  border-radius: 9px;
}
.back-mall:hover {
  background: rgba(255, 255, 255, 0.06);
  color: #fff;
}
.admin-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}
.admin-topbar {
  height: 66px;
  background: #fff;
  border-bottom: 1px solid #e9edf3;
  padding: 0 24px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  position: sticky;
  top: 0;
  z-index: 20;
}
.admin-topbar h1 {
  margin: 0;
  font-size: 18px;
}
.admin-topbar .muted {
  font-size: 11.5px;
}
.topbar-right {
  display: flex;
  align-items: center;
  gap: 12px;
}
.admin-chip {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 13px;
  font-weight: 600;
}
.admin-avatar {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  background: #1f2937;
  color: #fff;
  font-size: 12px;
}
.admin-content {
  padding: 20px 24px 30px;
  flex: 1;
  min-width: 0;
}
@media (max-width: 860px) {
  .sidebar {
    width: 64px;
  }
  .side-brand div,
  .side-link span,
  .back-mall {
    display: none;
  }
  .side-brand {
    justify-content: center;
    padding: 16px 8px;
  }
  .side-link {
    justify-content: center;
    padding: 12px 8px;
  }
  .admin-content {
    padding: 14px;
  }
  .admin-topbar {
    padding: 0 14px;
  }
  .admin-topbar .muted,
  .topbar-right .el-tag {
    display: none;
  }
}
</style>
