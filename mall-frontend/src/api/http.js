import axios from 'axios'
import { auth, clearUser, clearAdmin } from '../stores/auth'

function createHttp(tokenHeader, getToken, onUnauthorized) {
  const instance = axios.create({ baseURL: '/', timeout: 120000 })
  instance.interceptors.request.use((config) => {
    const token = getToken()
    if (token) config.headers[tokenHeader] = token
    return config
  })
  instance.interceptors.response.use(
    (response) => {
      if (response.config.responseType === 'blob') return response
      const body = response.data
      if (body && typeof body === 'object' && Object.prototype.hasOwnProperty.call(body, 'code')) {
        if (body.code === 1) return body.data
        return Promise.reject(new Error(body.msg || '请求失败'))
      }
      return body
    },
    (error) => {
      if (error.response && error.response.status === 401) {
        onUnauthorized()
        return Promise.reject(new Error('登录已过期，请重新登录'))
      }
      const data = error.response && error.response.data
      const msg = (data && (data.msg || data.message)) || error.message || '网络异常'
      return Promise.reject(new Error(msg))
    }
  )
  return instance
}

export const userHttp = createHttp(
  'authentication',
  () => auth.userToken,
  () => {
    clearUser()
    if (!location.hash.startsWith('#/admin') && location.hash !== '#/login') {
      location.hash = '#/login'
    }
  }
)

export const adminHttp = createHttp(
  'token',
  () => auth.adminToken,
  () => {
    clearAdmin()
    if (location.hash !== '#/admin/login') {
      location.hash = '#/admin/login'
    }
  }
)

export default userHttp
