import { reactive } from 'vue'

function readJson(key, fallback) {
  try {
    const raw = localStorage.getItem(key)
    return raw ? JSON.parse(raw) : fallback
  } catch (e) {
    return fallback
  }
}

export const auth = reactive({
  userToken: localStorage.getItem('mall_user_token') || '',
  userInfo: readJson('mall_user_info', null),
  adminToken: localStorage.getItem('mall_admin_token') || '',
  adminInfo: readJson('mall_admin_info', null)
})

export function setUserLogin(data) {
  auth.userToken = data.token || ''
  auth.userInfo = { id: data.id, openid: data.openid, name: (data.openid || '').replace(/^mock_/, '') }
  localStorage.setItem('mall_user_token', auth.userToken)
  localStorage.setItem('mall_user_info', JSON.stringify(auth.userInfo))
}

export function clearUser() {
  auth.userToken = ''
  auth.userInfo = null
  localStorage.removeItem('mall_user_token')
  localStorage.removeItem('mall_user_info')
}

export function setAdminLogin(data) {
  auth.adminToken = data.token || ''
  auth.adminInfo = { id: data.id, userName: data.userName, name: data.name }
  localStorage.setItem('mall_admin_token', auth.adminToken)
  localStorage.setItem('mall_admin_info', JSON.stringify(auth.adminInfo))
}

export function clearAdmin() {
  auth.adminToken = ''
  auth.adminInfo = null
  localStorage.removeItem('mall_admin_token')
  localStorage.removeItem('mall_admin_info')
}
