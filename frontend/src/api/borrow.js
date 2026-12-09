import request from '@/utils/request'
import { cleanParams } from '@/utils/params'

export function createBorrow(data) {
  return request.post('/borrows', data)
}

export function returnBorrow(id, data) {
  return request.put(`/borrows/${id}/return`, data || {})
}

export function renewBorrow(id) {
  return request.put(`/borrows/${id}/renew`)
}

export function getMyBorrows(params) {
  return request.get('/borrows/my', { params: cleanParams(params) })
}

export function getBorrows(params) {
  return request.get('/borrows', { params: cleanParams(params) })
}

export function getOverdueBorrows(params) {
  return request.get('/borrows/overdue', { params: cleanParams(params) })
}
