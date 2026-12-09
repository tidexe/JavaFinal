import request from '@/utils/request'
import { cleanParams } from '@/utils/params'

export function getReportSummary(params) {
  return request.get('/reports/summary', { params: cleanParams(params) })
}
