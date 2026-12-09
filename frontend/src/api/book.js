import request from '@/utils/request'
import { cleanParams } from '@/utils/params'

export function searchBooks(params) {
  return request.get('/books', { params: cleanParams(params) })
}

export function getBook(id) {
  return request.get(`/books/${id}`)
}

export function createBook(data) {
  return request.post('/books', data)
}

export function updateBook(id, data) {
  return request.put(`/books/${id}`, data)
}

export function deleteBook(id) {
  return request.delete(`/books/${id}`)
}
