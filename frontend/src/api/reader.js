import request from '@/utils/request'
import { cleanParams } from '@/utils/params'

export function searchReaders(params) {
  return request.get('/readers', { params: cleanParams(params) })
}

export function getReader(id) {
  return request.get(`/readers/${id}`)
}

export function updateReader(id, data) {
  return request.put(`/readers/${id}`, data)
}

export function updateReaderStatus(id, status) {
  return request.put(`/readers/${id}/status`, { status })
}
