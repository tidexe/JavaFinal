import axios from 'axios'
import { ElMessage } from 'element-plus'

import i18n from '@/i18n'
import { clearAuth, getToken } from './auth'
import { createRequestError, localizedErrorMessage } from './errors'
import { redirectToLogin } from './navigation'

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
        const message = localizedErrorMessage(body.code, body.message)
        ElMessage.error(message)
        return Promise.reject(
          createRequestError({
            message,
            code: body.code,
            status: response.status,
            response,
            data: body.data,
            serverMessage: body.message,
          })
        )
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
      const message = i18n.global.t('errors.sessionExpired')
      ElMessage.error(message)
      redirectToLogin()
      return Promise.reject(
        createRequestError({
          message,
          code: body.code,
          status,
          response: error.response,
          serverMessage: body?.message,
        })
      )
    }

    const message = !error.response
      ? i18n.global.t('errors.network')
      : localizedErrorMessage(body?.code, body?.message || error.message || i18n.global.t('errors.requestFailed'))
    ElMessage.error(message)
    return Promise.reject(
      createRequestError({
        message,
        code: body?.code ?? null,
        status: status ?? null,
        response: error.response,
        data: body?.data ?? null,
        serverMessage: body?.message ?? null,
      })
    )
  }
)

export default request
