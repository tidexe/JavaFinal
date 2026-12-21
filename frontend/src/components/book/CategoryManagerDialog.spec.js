import { createPinia, setActivePinia } from 'pinia'
import { nextTick } from 'vue'
import { ElMessage } from 'element-plus'
import { flushPromises } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import i18n from '@/i18n'
import {
  createCategory,
  deleteCategory,
  getCategories,
  updateCategory,
} from '@/api/category'
import { useUserStore } from '@/stores/user'
import { mountWithPlugins } from '@/test/mount'
import CategoryManagerDialog from './CategoryManagerDialog.vue'

vi.mock('@/api/category', () => ({
  getCategories: vi.fn(),
  createCategory: vi.fn(),
  updateCategory: vi.fn(),
  deleteCategory: vi.fn(),
}))

const tree = [
  {
    id: 3,
    name: 'Programming',
    code: 'PROG',
    parentId: null,
    sortOrder: 10,
    children: [{ id: 4, name: 'Java', code: 'JAVA', parentId: 3, sortOrder: 1, children: [] }],
  },
]

function findButton(wrapper, text) {
  return wrapper.findAll('button').find((button) => button.text().includes(text))
}

async function openDialog(role = 'ADMIN') {
  const pinia = createPinia()
  setActivePinia(pinia)
  const store = useUserStore()
  store.user = { id: 1, username: 'tester', role }
  store.token = 'token'
  const wrapper = mountWithPlugins(CategoryManagerDialog, {
    props: { modelValue: false },
    global: { plugins: [pinia] },
  })
  await wrapper.setProps({ modelValue: true })
  await flushPromises()
  await nextTick()
  return wrapper
}

describe('CategoryManagerDialog', () => {
  beforeEach(() => {
    i18n.global.locale.value = 'en'
    getCategories.mockResolvedValue(tree)
    vi.spyOn(ElMessage, 'success').mockImplementation(() => {})
  })

  it('loads and renders the category tree with admin actions', async () => {
    const wrapper = await openDialog('ADMIN')

    expect(getCategories).toHaveBeenCalledTimes(1)
    expect(wrapper.text()).toContain('Programming')
    expect(wrapper.text()).toContain('PROG')
    expect(wrapper.text()).toContain('Java')

    const deleteButtons = wrapper.findAll('button').filter((b) => b.text() === 'Delete')
    expect(deleteButtons).toHaveLength(2)
  })

  it('hides delete actions from librarians', async () => {
    const wrapper = await openDialog('LIBRARIAN')

    const deleteButtons = wrapper.findAll('button').filter((b) => b.text() === 'Delete')
    expect(deleteButtons).toHaveLength(0)
    expect(findButton(wrapper, 'Edit')).toBeTruthy()
  })

  it('creates a top-level category and emits changed', async () => {
    createCategory.mockResolvedValue({ id: 9 })
    const wrapper = await openDialog('ADMIN')

    await findButton(wrapper, 'New category').trigger('click')
    const inputs = wrapper.findAll('.category-form-card input')
    await inputs[0].setValue('Science')
    await inputs[1].setValue('SCI')
    await findButton(wrapper, 'Create category').trigger('click')
    await flushPromises()

    expect(createCategory).toHaveBeenCalledWith({
      name: 'Science',
      code: 'SCI',
      parentId: null,
      sortOrder: 0,
    })
    expect(ElMessage.success).toHaveBeenCalledWith('Category created')
    expect(wrapper.emitted('changed')).toHaveLength(1)
    expect(getCategories).toHaveBeenCalledTimes(2)
  })

  it('edits a category, keeping its parent when unchanged', async () => {
    updateCategory.mockResolvedValue({ id: 4 })
    const wrapper = await openDialog('ADMIN')

    const editButtons = wrapper.findAll('button').filter((b) => b.text() === 'Edit')
    await editButtons[1].trigger('click')
    await nextTick()

    const inputs = wrapper.findAll('.category-form-card input')
    await inputs[0].setValue('Java 17')
    await findButton(wrapper, 'Save changes').trigger('click')
    await flushPromises()

    expect(updateCategory).toHaveBeenCalledWith(4, {
      name: 'Java 17',
      code: 'JAVA',
      sortOrder: 1,
      parentId: 3,
    })
    expect(wrapper.emitted('changed')).toHaveLength(1)
  })

  it('deletes a category only for admins', async () => {
    deleteCategory.mockResolvedValue()
    const wrapper = await openDialog('ADMIN')

    const deleteButton = wrapper.findAll('button').filter((b) => b.text() === 'Delete')[0]
    await deleteButton.trigger('click')
    const confirm = document.querySelector('.el-message-box__btns .el-button--primary')
    expect(confirm).toBeTruthy()
    confirm.click()
    await flushPromises()

    expect(deleteCategory).toHaveBeenCalledWith(3)
    expect(ElMessage.success).toHaveBeenCalledWith('Category deleted')
  })
})
