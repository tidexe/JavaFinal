import request from '@/utils/request'
import { cleanParams } from '@/utils/params'

export function getMyFines(params) {
  return request.get('/fines/my', { params: cleanParams(params) })
}

export function getFines(params) {
  return request.get('/fines', { params: cleanParams(params) })
}
