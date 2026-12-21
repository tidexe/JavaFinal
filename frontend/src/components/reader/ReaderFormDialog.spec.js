import { nextTick } from 'vue'
import { ElMessage } from 'element-plus'
import { flushPromises } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import i18n from '@/i18n'
import { updateReader } from '@/api/reader'
import { mountWithPlugins } from '@/test/mount'
import ReaderFormDialog from './ReaderFormDialog.vue'

vi.mock('@/api/reader', () => ({
  updateReader: vi.fn(),
}))

function findButton(wrapper, text) {
  return wrapper.findAll('button').find((button) => button.text().includes(text))
}

describe('ReaderFormDialog', () => {
  beforeEach(() => {
    i18n.global.locale.value = 'en'
    vi.spyOn(ElMessage, 'success').mockImplementation(() => {})
  })

  it('prefills the reader and submits an updated payload', async () => {
    updateReader.mockResolvedValue({})
    const reader = {
      id: 1,
      cardNo: 'R202600001',
      name: 'Zhang San',
      email: 'zhang@example.com',
      phone: '13800138000',
      maxBorrow: 5,
    }
    const wrapper = mountWithPlugins(ReaderFormDialog, {
      props: { modelValue: false, reader },
    })

    await wrapper.setProps({ modelValue: true })
    await nextTick()

    const inputs = wrapper.findAll('input')
    expect(inputs[0].element.value).toBe('Zhang San')
    expect(inputs[1].element.value).toBe('zhang@example.com')
    expect(inputs[2].element.value).toBe('13800138000')

    await inputs[0].setValue('Zhang Sanfeng')
    wrapper.findComponent({ name: 'ElInputNumber' }).vm.$emit('update:modelValue', 8)

    await findButton(wrapper, 'Save changes').trigger('click')
    await flushPromises()

    expect(updateReader).toHaveBeenCalledWith(1, {
      name: 'Zhang Sanfeng',
      email: 'zhang@example.com',
      phone: '13800138000',
      maxBorrow: 8,
    })
    expect(ElMessage.success).toHaveBeenCalledWith('Reader profile updated')
    expect(wrapper.emitted('saved')).toHaveLength(1)
    expect(wrapper.emitted('update:modelValue')?.[0]).toEqual([false])
  })

  it('blocks an invalid email or blank name', async () => {
    const wrapper = mountWithPlugins(ReaderFormDialog, {
      props: {
        modelValue: false,
        reader: { id: 1, name: 'Zhang San', email: '', phone: '', maxBorrow: 5 },
      },
    })
    await wrapper.setProps({ modelValue: true })
    await nextTick()

    await wrapper.findAll('input')[0].setValue('')
    await wrapper.findAll('input')[1].setValue('not-an-email')
    await findButton(wrapper, 'Save changes').trigger('click')
    await flushPromises()
    // Element Plus debounces error-message rendering by 100ms.
    await new Promise((resolve) => setTimeout(resolve, 150))

    expect(updateReader).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('Name is required')
    expect(wrapper.text()).toContain('Enter a valid email address')
  })

  it('stays open when the update fails', async () => {
    updateReader.mockRejectedValue(new Error('conflict'))
    const wrapper = mountWithPlugins(ReaderFormDialog, {
      props: {
        modelValue: false,
        reader: { id: 1, name: 'Zhang San', email: '', phone: '', maxBorrow: 5 },
      },
    })
    await wrapper.setProps({ modelValue: true })
    await nextTick()

    await findButton(wrapper, 'Save changes').trigger('click')
    await flushPromises()

    expect(updateReader).toHaveBeenCalledTimes(1)
    expect(ElMessage.success).not.toHaveBeenCalled()
    expect(wrapper.emitted('saved')).toBeUndefined()
    expect(wrapper.emitted('update:modelValue')).toBeUndefined()
  })
})
