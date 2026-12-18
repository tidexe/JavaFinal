import axios from 'axios'
import { ElMessage } from 'element-plus'

import i18n from '@/i18n'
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
        const message = body.message || i18n.global.t('errors.requestFailed')
        ElMessage.error(message)
        return Promise.reject(new Error(message))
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
      ElMessage.error(i18n.global.t('errors.sessionExpired'))
      if (!window.location.pathname.endsWith('/login')) {
        window.location.assign('/login')
      }
      return Promise.reject(error)
    }

    if (!error.response) {
      ElMessage.error(i18n.global.t('errors.network'))
    } else {
      ElMessage.error(
        body?.message || error.message || i18n.global.t('errors.requestFailed')
      )
    }
    return Promise.reject(error)
  }
)

export default request
