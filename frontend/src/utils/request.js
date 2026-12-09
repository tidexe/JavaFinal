import axios from 'axios'
import { ElMessage } from 'element-plus'

import { clearAuth, getToken } from './auth'

const request = axios.create({
  baseURL: '/api/v1',
  timeout: 15000,
})

request.interceptors.request.use((config) => {
  const token = getToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

request.interceptors.response.use(
  (response) => {
    const body = response.data
    if (body && typeof body === 'object' && typeof body.code === 'number') {
      if (body.code !== 0) {
        ElMessage.error(body.message || 'Request failed')
        return Promise.reject(new Error(body.message || 'Request failed'))
      }
      return body.data
    }
    return body
  },
  (error) => {
    const status = error.response?.status
    const body = error.response?.data

    if (status === 401 && body?.code === 40100) {
      clearAuth()
      ElMessage.error('Session expired, please sign in again')
      if (!window.location.pathname.endsWith('/login')) {
        window.location.assign('/login')
      }
      return Promise.reject(error)
    }

    if (!error.response) {
      ElMessage.error('Network error — is the backend running?')
    } else {
      ElMessage.error(body?.message || error.message || 'Request failed')
    }
    return Promise.reject(error)
  }
)

export default request
