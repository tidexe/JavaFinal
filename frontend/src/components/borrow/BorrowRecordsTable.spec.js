import { nextTick } from 'vue'
import { describe, expect, it } from 'vitest'

import { mountWithPlugins } from '@/test/mount'
import BorrowRecordsTable from './BorrowRecordsTable.vue'

const records = [
  {
    id: 5001,
    bookId: 101,
    bookTitle: 'Clean Code',
    readerId: 1,
    readerName: 'Zhang San',
    readerCardNo: 'R202600001',
    borrowDate: '2026-12-01T10:00:00',
    dueDate: '2026-12-31T10:00:00',
    returnDate: null,
    status: 'BORROWED',
    renewCount: 0,
    fineAmount: 0,
    remark: 'First edition',
  },
  {
    id: 5002,
    bookId: 102,
    bookTitle: 'The Pragmatic Programmer',
    readerId: 1,
    readerName: 'Zhang San',
    readerCardNo: 'R202600001',
    borrowDate: '2026-11-01T10:00:00',
    dueDate: '2026-12-01T10:00:00',
    returnDate: '2026-12-10T09:15:00',
    status: 'RETURNED',
    renewCount: 1,
    fineAmount: 2.5,
    remark: 'Returned in good condition',
  },
]

describe('BorrowRecordsTable', () => {
  it('shows return date, remark, fine and reader details', async () => {
    const wrapper = mountWithPlugins(BorrowRecordsTable, {
      props: { records, canReturn: true, canRenew: true },
    })
    await nextTick()
    await nextTick()

    const text = wrapper.text()
    expect(text).toContain('Returned')
    expect(text).toContain('Remark')
    expect(text).toContain('2026-12-10 09:15')
    expect(text).toContain('Returned in good condition')
    expect(text).toContain('2.50')
    expect(text).toContain('Zhang San')
    expect(text).toContain('R202600001')
  })

  it('emits renew for a borrowed record and return for an active record', async () => {
    const wrapper = mountWithPlugins(BorrowRecordsTable, {
      props: { records, canReturn: true, canRenew: true },
    })
    await nextTick()
    await nextTick()

    const renewButton = wrapper.findAll('button').find((button) => button.text() === 'Renew')
    await renewButton.trigger('click')
    expect(wrapper.emitted('renew')?.[0]).toEqual([records[0]])

    const returnButtons = wrapper.findAll('button').filter((button) => button.text() === 'Return')
    expect(returnButtons).toHaveLength(1)
    await returnButtons[0].trigger('click')
    expect(wrapper.emitted('return')?.[0]).toEqual([records[0]])
  })

  it('renders an error state with a retry event instead of the empty state', async () => {
    const wrapper = mountWithPlugins(BorrowRecordsTable, {
      props: { records: [], error: true },
    })

    expect(wrapper.text()).toContain('Could not load this data')
    expect(wrapper.text()).not.toContain('No loan records yet')

    const retryButton = wrapper.findAll('button').find((button) => button.text() === 'Try again')
    await retryButton.trigger('click')
    expect(wrapper.emitted('retry')).toHaveLength(1)
  })

  it('renders the empty state when there is no error', () => {
    const wrapper = mountWithPlugins(BorrowRecordsTable, {
      props: { records: [], error: false },
    })

    expect(wrapper.text()).toContain('No loan records yet')
    expect(wrapper.text()).not.toContain('Could not load this data')
  })
})
