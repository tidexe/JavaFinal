export function formatDate(value) {
  if (!value) return '—'
  return String(value).slice(0, 10)
}

export function formatDateTime(value) {
  if (!value) return '—'
  return String(value).replace('T', ' ').slice(0, 16)
}

export function formatMoney(value) {
  return Number(value || 0).toFixed(2)
}

export function initials(text) {
  const words = String(text || '?').trim().split(/\s+/).filter(Boolean)
  if (!words.length) return '?'
  if (words.length === 1) return words[0].slice(0, 2).toUpperCase()
  return (words[0][0] + words[words.length - 1][0]).toUpperCase()
}

const BORROW_TAG_TYPES = {
  BORROWED: 'primary',
  OVERDUE: 'danger',
  RETURNED: 'info',
}

const FINE_TAG_TYPES = {
  UNPAID: 'danger',
  PAID: 'success',
  WAIVED: 'info',
}

export function borrowStatusType(status) {
  return BORROW_TAG_TYPES[status] || 'info'
}

export function fineStatusType(status) {
  return FINE_TAG_TYPES[status] || 'info'
}

export function todayString() {
  const now = new Date()
  const month = String(now.getMonth() + 1).padStart(2, '0')
  const day = String(now.getDate()).padStart(2, '0')
  return `${now.getFullYear()}-${month}-${day}`
}

export function daysAgoString(days) {
  const date = new Date()
  date.setDate(date.getDate() - days)
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${date.getFullYear()}-${month}-${day}`
}
