import { createRouter, createWebHashHistory } from 'vue-router'
import { auth } from '../stores/auth'

const routes = [
  {
    path: '/login',
    name: 'UserLogin',
    component: () => import('../views/user/UserLogin.vue'),
    meta: { public: true, title: '用户登录' }
  },
  {
    path: '/',
    component: () => import('../layouts/UserLayout.vue'),
    children: [
      { path: '', name: 'MallHome', component: () => import('../views/user/MallHome.vue'), meta: { title: '商城首页' } },
      { path: 'cart', name: 'Cart', component: () => import('../views/user/CartView.vue'), meta: { title: '购物车' } },
      { path: 'orders', name: 'Orders', component: () => import('../views/user/OrdersView.vue'), meta: { title: '我的订单' } },
      { path: 'chat', name: 'Chat', component: () => import('../views/user/ChatView.vue'), meta: { title: 'AI 智能导购' } }
    ]
  },
  {
    path: '/admin/login',
    name: 'AdminLogin',
    component: () => import('../views/admin/AdminLogin.vue'),
    meta: { public: true, title: '管理后台登录' }
  },
  {
    path: '/admin',
    component: () => import('../layouts/AdminLayout.vue'),
    redirect: '/admin/dashboard',
    children: [
      { path: 'dashboard', name: 'AdminDashboard', component: () => import('../views/admin/AdminDashboard.vue'), meta: { title: '数据看板' } },
      { path: 'categories', name: 'AdminCategories', component: () => import('../views/admin/AdminCategories.vue'), meta: { title: '分类管理' } },
      { path: 'products', name: 'AdminProducts', component: () => import('../views/admin/AdminProducts.vue'), meta: { title: '商品管理' } },
      { path: 'combos', name: 'AdminCombos', component: () => import('../views/admin/AdminCombos.vue'), meta: { title: '组合套餐' } },
      { path: 'orders', name: 'AdminOrders', component: () => import('../views/admin/AdminOrders.vue'), meta: { title: '订单管理' } },
      { path: 'knowledge', name: 'AdminKnowledge', component: () => import('../views/admin/AdminKnowledge.vue'), meta: { title: '知识库管理' } }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/' }
]

const router = createRouter({
  history: createWebHashHistory(),
  routes,
  scrollBehavior() {
    return { top: 0 }
  }
})

router.beforeEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} · 云选商城` : '云选商城'
  if (to.path.startsWith('/admin')) {
    if (to.path !== '/admin/login' && !auth.adminToken) {
      return { path: '/admin/login' }
    }
    if (to.path === '/admin/login' && auth.adminToken) {
      return { path: '/admin/dashboard' }
    }
    return true
  }
  if (to.path !== '/login' && !auth.userToken) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.path === '/login' && auth.userToken) {
    return { path: '/' }
  }
  return true
})

export default router
