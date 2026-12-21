import { nextTick } from 'vue'
import { ElMessage } from 'element-plus'
import { flushPromises } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import i18n from '@/i18n'
import { createBook, updateBook } from '@/api/book'
import { mountWithPlugins } from '@/test/mount'
import BookFormDialog from './BookFormDialog.vue'

vi.mock('@/api/book', () => ({
  createBook: vi.fn(),
  updateBook: vi.fn(),
}))

const categories = [
  { id: 3, name: 'Programming', children: [{ id: 4, name: 'Java', children: [] }] },
]

function findButton(wrapper, text) {
  return wrapper.findAll('button').find((button) => button.text().includes(text))
}

function fillRequiredFields(wrapper, { isbn, title, author, categoryId }) {
  wrapper.find('input[placeholder="978-7-111-12345-6"]').setValue(isbn)
  wrapper.find('input[placeholder="Clean Code"]').setValue(title)
  wrapper.find('input[placeholder="Robert C. Martin"]').setValue(author)
  wrapper.findComponent({ name: 'ElTreeSelect' }).vm.$emit('update:modelValue', categoryId)
}

describe('BookFormDialog', () => {
  beforeEach(() => {
    i18n.global.locale.value = 'en'
    vi.spyOn(ElMessage, 'success').mockImplementation(() => {})
  })

  it('shows validation messages and does not submit an empty form', async () => {
    const wrapper = mountWithPlugins(BookFormDialog, {
      props: { modelValue: true, book: null, categories },
    })
    await nextTick()

    await findButton(wrapper, 'Create book').trigger('click')
    await flushPromises()
    // Element Plus debounces error-message rendering by 100ms.
    await new Promise((resolve) => setTimeout(resolve, 150))

    expect(createBook).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('ISBN is required')
    expect(wrapper.text()).toContain('Title is required')
    expect(wrapper.text()).toContain('Author is required')
    expect(wrapper.text()).toContain('Category is required')
  })

  it('creates a book with numeric stock/status and closes on success', async () => {
    createBook.mockResolvedValue({ id: 999 })
    const wrapper = mountWithPlugins(BookFormDialog, {
      props: { modelValue: true, book: null, categories },
    })
    await nextTick()

    fillRequiredFields(wrapper, {
      isbn: '978-0-13-235088-4',
      title: 'Clean Architecture',
      author: 'Robert C. Martin',
      categoryId: 3,
    })
    wrapper.findComponent({ name: 'ElInputNumber' }).vm.$emit('update:modelValue', 4)

    await findButton(wrapper, 'Create book').trigger('click')
    await flushPromises()

    expect(createBook).toHaveBeenCalledTimes(1)
    expect(createBook).toHaveBeenCalledWith(
      expect.objectContaining({
        isbn: '978-0-13-235088-4',
        title: 'Clean Architecture',
        author: 'Robert C. Martin',
        categoryId: 3,
        totalStock: 4,
        status: 1,
      })
    )
    expect(updateBook).not.toHaveBeenCalled()
    expect(ElMessage.success).toHaveBeenCalledWith('Book added to the catalogue')
    expect(wrapper.emitted('saved')).toHaveLength(1)
    expect(wrapper.emitted('update:modelValue')?.[0]).toEqual([false])
  })

  it('prefills the form for edit and sends a PUT payload', async () => {
    updateBook.mockResolvedValue({ id: 101 })
    const book = {
      id: 101,
      isbn: '978-0132350884',
      title: 'Clean Code',
      author: 'Robert C. Martin',
      publisher: 'Prentice Hall',
      publishDate: '2008-08-01',
      categoryId: 3,
      totalStock: 5,
      coverUrl: '/covers/101.jpg',
      location: 'A2-03-11',
      description: 'A handbook of agile software craftsmanship.',
      status: 1,
    }
    const wrapper = mountWithPlugins(BookFormDialog, {
      props: { modelValue: false, book, categories },
    })

    await wrapper.setProps({ modelValue: true })
    await nextTick()

    expect(wrapper.find('input[placeholder="978-7-111-12345-6"]').element.value).toBe('978-0132350884')
    expect(wrapper.find('input[placeholder="Clean Code"]').element.value).toBe('Clean Code')
    expect(wrapper.find('input[placeholder="Robert C. Martin"]').element.value).toBe(
      'Robert C. Martin'
    )

    wrapper.find('input[placeholder="Clean Code"]').setValue('Clean Code 2nd ed.')
    await findButton(wrapper, 'Save changes').trigger('click')
    await flushPromises()

    expect(updateBook).toHaveBeenCalledWith(
      101,
      expect.objectContaining({
        title: 'Clean Code 2nd ed.',
        totalStock: 5,
        status: 1,
      })
    )
    expect(createBook).not.toHaveBeenCalled()
    expect(ElMessage.success).toHaveBeenCalledWith('Book updated')
    expect(wrapper.emitted('saved')).toHaveLength(1)
    expect(wrapper.emitted('update:modelValue')?.[0]).toEqual([false])
  })

  it('keeps the dialog open and shows no success toast when the API fails', async () => {
    createBook.mockRejectedValue(new Error('conflict'))
    const wrapper = mountWithPlugins(BookFormDialog, {
      props: { modelValue: true, book: null, categories },
    })
    await nextTick()

    fillRequiredFields(wrapper, {
      isbn: '978-0-13-235088-4',
      title: 'Clean Architecture',
      author: 'Robert C. Martin',
      categoryId: 3,
    })
    await findButton(wrapper, 'Create book').trigger('click')
    await flushPromises()

    expect(createBook).toHaveBeenCalledTimes(1)
    expect(ElMessage.success).not.toHaveBeenCalled()
    expect(wrapper.emitted('saved')).toBeUndefined()
    expect(wrapper.emitted('update:modelValue')).toBeUndefined()
  })
})
