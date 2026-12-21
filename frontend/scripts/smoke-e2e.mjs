/**
 * Browser smoke test for the staff and reader journeys (Phase 5 hardening).
 *
 * Prerequisites: backend on :8081 and Vite dev server on :5174
 *   backend:  cd backend && ./mvnw spring-boot:run
 *   frontend: cd frontend && npm run dev -- --port 5174
 *   run:      cd frontend && npm run smoke
 *
 * Optional env:
 *   E2E_BASE_URL        default http://localhost:5174
 *   E2E_BROWSER_PATH    path to Chrome/Chromium/Edge (auto-detected if omitted)
 *   E2E_SCREENSHOT_DIR  write success screenshots into this directory
 *
 * The run is idempotent: it first cleans up smoke books/categories and any active
 * loan on seed book 101 through the API, uses unique names per run, and removes
 * the smoke book/category and unsettled loans in a teardown block. It still
 * creates one self-registered reader account per run (there is no reader-delete
 * endpoint yet), which is disabled by the reader-management step.
 */
import assert from 'node:assert/strict'
import fs from 'node:fs'
import path from 'node:path'
import { chromium } from 'playwright-core'

const BASE = process.env.E2E_BASE_URL || 'http://localhost:5174'
const SHOTS = process.env.E2E_SCREENSHOT_DIR || ''
const SEED_PASSWORD = 'ChangeMe123!'
const SMOKE_PASSWORD = 'SmokeTest123!'
const STAMP = Date.now().toString(36).toUpperCase()
const SMOKE_READER_NAME = `Smoke Reader ${STAMP}`
const SMOKE_USERNAME = `smoke_${STAMP.toLowerCase()}`
const SMOKE_BOOK_TITLE = `Smoke Test Book ${STAMP}`
const SMOKE_BOOK_ISBN = `SMK-${STAMP}`
const SMOKE_CATEGORY_NAME = `Smoke Category ${STAMP}`
const SMOKE_CATEGORY_CODE = `SMK${STAMP}`
const SMOKE_CHILD_NAME = `Smoke Child ${STAMP}`
const SMOKE_CHILD_CODE = `SMK${STAMP}C`

function findBrowser() {
  const candidates = [
    process.env.E2E_BROWSER_PATH,
    process.env.E2E_BROWSER, // legacy alias from the Phase 4 script
    process.platform === 'win32'
      ? 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe'
      : null,
    process.platform === 'win32'
      ? 'C:/Program Files/Google/Chrome/Application/chrome.exe'
      : null,
    '/usr/bin/google-chrome',
    '/usr/bin/chromium',
    '/usr/bin/chromium-browser',
    '/usr/bin/microsoft-edge',
    '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome',
  ].filter(Boolean)
  return candidates.find((candidate) => fs.existsSync(candidate)) || null
}

const BROWSER_PATH = findBrowser()
if (!BROWSER_PATH) {
  throw new Error(
    'No Chrome/Chromium/Edge browser found. Set E2E_BROWSER_PATH to the browser executable.'
  )
}

const created = {
  bookId: null,
  categoryId: null,
  childCategoryId: null,
  readerId: null,
  userId: null,
  cardNo: null,
}
let adminToken = null

function step(message) {
  console.log(`• ${message}`)
}

async function api(method, apiPath, { token, body } = {}) {
  const response = await fetch(`${BASE}/api/v1${apiPath}`, {
    method,
    headers: {
      ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}),
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body === undefined ? undefined : JSON.stringify(body),
  })
  const payload = await response.json().catch(() => null)
  return { status: response.status, payload }
}

async function apiData(method, apiPath, options) {
  const { status, payload } = await api(method, apiPath, options)
  if (status >= 400 || !payload || payload.code !== 0) {
    throw new Error(`${method} ${apiPath} failed: HTTP ${status} ${JSON.stringify(payload)}`)
  }
  return payload.data
}

function flattenCategories(nodes, depth = 0, out = []) {
  for (const node of nodes || []) {
    out.push({ ...node, depth })
    flattenCategories(node.children, depth + 1, out)
  }
  return out
}

async function cleanupSeedBookLoans(token) {
  if (!token) return
  for (const status of ['BORROWED', 'OVERDUE']) {
    const pageData = await apiData(
      'GET',
      `/borrows?status=${status}&bookId=101&page=1&size=100`,
      { token }
    )
    for (const record of pageData.content || []) {
      const result = await api('PUT', `/borrows/${record.id}/return`, {
        token,
        body: { remark: 'Smoke preflight cleanup' },
      })
      if (result.status >= 400) {
        console.warn(`  could not return leftover borrow ${record.id}: HTTP ${result.status}`)
      }
    }
  }
}

async function preflight() {
  step('preflight: seed state and leftover cleanup via API')
  adminToken = (
    await apiData('POST', '/auth/login', {
      body: { username: 'admin', password: SEED_PASSWORD },
    })
  ).token

  await cleanupSeedBookLoans(adminToken)

  const book101 = await apiData('GET', '/books/101', { token: adminToken })
  if (book101.availableStock <= 0) {
    throw new Error(
      `seed book 101 has no available stock (${book101.availableStock}/${book101.totalStock})`
    )
  }
  if (book101.availableStock !== book101.totalStock) {
    console.warn(
      `  seed book 101 stock is ${book101.availableStock}/${book101.totalStock} after cleanup`
    )
  }

  const readerSearch = await apiData('GET', '/readers?keyword=R202600001&page=1&size=5', {
    token: adminToken,
  })
  const seedReader = (readerSearch.content || [])[0]
  if (seedReader && seedReader.status !== 1) {
    await api('PUT', `/readers/${seedReader.id}/status`, {
      token: adminToken,
      body: { status: 1 },
    })
  }

  const leftoverBooks = await apiData(
    'GET',
    `/books?keyword=${encodeURIComponent('Smoke Test Book')}&page=1&size=100`,
    { token: adminToken }
  )
  for (const book of leftoverBooks.content || []) {
    if (String(book.isbn).startsWith('SMK-')) {
      await api('DELETE', `/books/${book.id}`, { token: adminToken })
    }
  }

  const tree = await apiData('GET', '/categories', { token: adminToken })
  const leftovers = flattenCategories(tree)
    .filter((node) => String(node.code).startsWith('SMK'))
    .sort((a, b) => b.depth - a.depth)
  for (const node of leftovers) {
    await api('DELETE', `/categories/${node.id}`, { token: adminToken })
  }
}

async function teardown() {
  if (!adminToken) return
  step('teardown: remove smoke records and settle loans')
  try {
    await cleanupSeedBookLoans(adminToken)
  } catch (error) {
    console.warn(`  loan cleanup failed: ${error.message}`)
  }
  for (const [kind, id] of [
    ['books', created.bookId],
    ['categories', created.childCategoryId],
    ['categories', created.categoryId],
  ]) {
    if (!id) continue
    const result = await api('DELETE', `/${kind}/${id}`, { token: adminToken })
    if (result.status >= 400 && result.status !== 404) {
      console.warn(`  could not delete ${kind}/${id}: HTTP ${result.status}`)
    }
  }
}

const browser = await chromium.launch({ executablePath: BROWSER_PATH, headless: true })
const page = await browser.newPage({ viewport: { width: 1440, height: 900 } })
page.setDefaultTimeout(15000)

const pageErrors = []
const unexpectedApiErrors = []

page.on('console', (message) => {
  if (message.type() === 'error' || message.type() === 'warning') {
    console.log(`browser ${message.type()}: ${message.text()}`)
  }
})
page.on('pageerror', (error) => {
  pageErrors.push(error.message)
  console.log(`page error: ${error.message}`)
})
page.on('requestfailed', (request) =>
  console.log(`request failed: ${request.url()} ${request.failure()?.errorText}`)
)
page.on('response', (response) => {
  if (response.url().includes('/api/v1/')) {
    console.log(`api ${response.status()} ${response.url()}`)
    if (response.status() >= 400) {
      unexpectedApiErrors.push(`${response.status()} ${response.url()}`)
    }
  }
})

function apiPath(response) {
  try {
    return new URL(response.url()).pathname
  } catch {
    return ''
  }
}

function waitForApi(method, matcher, status = 200) {
  return page.waitForResponse((response) => {
    if (response.request().method() !== method) return false
    if (response.status() !== status) return false
    const pathname = apiPath(response)
    return typeof matcher === 'string'
      ? pathname === `/api/v1${matcher}`
      : matcher.test(pathname)
  })
}

async function shot(name) {
  if (!SHOTS) return
  await page
    .waitForFunction(() => !document.querySelector('.el-message'), null, { timeout: 8000 })
    .catch(() => {})
  await page.waitForTimeout(400)
  fs.mkdirSync(SHOTS, { recursive: true })
  await page.screenshot({ path: path.join(SHOTS, name), fullPage: true })
}

async function clickMenu(label) {
  await page.locator('.app-menu').getByText(label, { exact: true }).click()
}

async function login(username, password, { apis = [] } = {}) {
  await page.goto(`${BASE}/login`)
  await page.waitForSelector('input[autocomplete="username"]')
  await page.fill('input[autocomplete="username"]', username)
  await page.fill('input[autocomplete="current-password"]', password)
  const waits = [
    waitForApi('POST', '/auth/login', 200),
    ...apis.map(([method, matcher, status]) => waitForApi(method, matcher, status ?? 200)),
  ]
  await page.getByRole('button', { name: 'Continue' }).click()
  await Promise.all(waits)
  await page.waitForURL((url) => !url.pathname.endsWith('/login'))
}

async function logout() {
  await page.locator('.user-chip').click()
  await page.locator('.el-dropdown-menu__item:visible').getByText('Sign out').click()
  await page.waitForURL(/\/login$/)
  const token = await page.evaluate(() => window.localStorage.getItem('library.token'))
  assert.equal(token, null, 'logout must clear the stored token')
}

async function confirmMessageBox(buttonName, { promptText } = {}) {
  const box = page.locator('.el-message-box')
  await box.waitFor()
  if (promptText !== undefined) {
    await box.locator('input').fill(promptText)
  }
  await box.locator('.el-message-box__btns').getByRole('button', { name: buttonName, exact: true }).click()
}

function categoryNode(name) {
  return page.locator('.category-node').filter({ hasText: name })
}

try {
  await preflight()

  step('locale switch to zh-CN persists across reload')
  await page.goto(`${BASE}/login`)
  await page.waitForSelector('.locale-trigger')
  await page.locator('.locale-trigger').click()
  await page.locator('.el-dropdown-menu__item:visible').getByText('简体中文').click()
  await page.locator('h2', { hasText: '登录' }).waitFor()
  assert.equal(await page.evaluate(() => document.documentElement.lang), 'zh-CN')
  await shot('phase5-login-zh-CN.png')
  await page.reload()
  await page.locator('h2', { hasText: '登录' }).waitFor()
  await page.locator('.locale-trigger').click()
  await page.locator('.el-dropdown-menu__item:visible').getByText('English').click()
  await page.locator('h2', { hasText: 'Sign in' }).waitFor()
  assert.equal(await page.evaluate(() => document.documentElement.lang), 'en')

  step('register a reader, sign in, view profile and sign out')
  await page.goto(`${BASE}/register`)
  await page.getByLabel('Username').fill(SMOKE_USERNAME)
  await page.getByLabel('Full name').fill(SMOKE_READER_NAME)
  await page.getByLabel('Password', { exact: true }).fill(SMOKE_PASSWORD)
  await page.getByLabel('Confirm password').fill(SMOKE_PASSWORD)
  await page.getByLabel('Email').fill(`${SMOKE_USERNAME}@example.com`)
  await page.getByLabel('Phone').fill('555-0100')
  const registerResponse = await Promise.all([
    waitForApi('POST', '/auth/register', 201),
    page.getByRole('button', { name: 'Create account' }).click(),
  ]).then(([response]) => response)
  const registerBody = await registerResponse.json()
  created.readerId = registerBody.data.readerId
  created.userId = registerBody.data.userId
  created.cardNo = registerBody.data.cardNo
  assert.ok(created.cardNo, 'registration must return a card number')
  await page
    .locator('.el-message', { hasText: `your card number is ${created.cardNo}` })
    .waitFor()
  await page.waitForURL(/\/login\?username=/)
  assert.equal(await page.inputValue('input[autocomplete="username"]'), SMOKE_USERNAME)

  await page.fill('input[autocomplete="current-password"]', SMOKE_PASSWORD)
  await Promise.all([
    waitForApi('POST', '/auth/login', 200),
    waitForApi('GET', '/auth/me', 200),
    page.getByRole('button', { name: 'Continue' }).click(),
  ])
  await page.waitForURL(/\/books$/)
  await page.waitForSelector('.app-menu')
  assert.equal(await page.locator('.app-menu').getByText('Circulation desk').count(), 0)

  await Promise.all([
    waitForApi('GET', '/auth/me', 200),
    clickMenu('My profile'),
  ])
  await page.waitForURL(/\/profile$/)
  await page.locator('.profile-card').waitFor()
  assert.match(await page.locator('.profile-card').innerText(), new RegExp(created.cardNo))
  assert.match(await page.locator('.profile-card').innerText(), new RegExp(SMOKE_READER_NAME))
  await logout()

  step('librarian signs in and loads the dashboard')
  await login('librarian01', SEED_PASSWORD, { apis: [['GET', '/reports/summary', 200]] })
  await page.waitForSelector('.stat-grid')
  assert.match(page.url(), /\/dashboard$/)
  assert.equal(await page.getByRole('heading', { name: 'Dashboard' }).count(), 1)
  await page.waitForFunction(() => document.querySelectorAll('canvas').length >= 1)
  await shot('phase4-dashboard.png')

  step('catalogue search and book detail')
  await Promise.all([
    waitForApi('GET', '/books', 200),
    waitForApi('GET', '/categories', 200),
    clickMenu('Catalogue'),
  ])
  await page.waitForURL(/\/books$/)
  const keywordInput = page.locator('input[placeholder="Title, author, ISBN, publisher"]')
  await keywordInput.fill('Clean')
  await Promise.all([
    waitForApi('GET', '/books', 200),
    keywordInput.press('Enter'),
  ])
  await page.locator('.el-table__row').first().getByText('Clean Code').waitFor()
  await Promise.all([
    waitForApi('GET', '/books/101', 200),
    page.locator('.el-table__row').first().getByRole('button', { name: 'View' }).click(),
  ])
  await page.waitForURL(/\/books\/101$/)
  await page.waitForSelector('.meta-grid')
  assert.match(await page.locator('.detail-title').innerText(), /Clean Code/)
  await shot('phase4-book-detail.png')
  await Promise.all([waitForApi('GET', '/books', 200), page.getByText('← Back to catalogue').click()])
  await page.waitForURL(/\/books$/)

  step('category CRUD: create parent, edit, add child, delete as admin later')
  await Promise.all([
    waitForApi('GET', '/categories', 200),
    page.getByRole('button', { name: 'Manage categories' }).click(),
  ])
  await page.locator('.category-manager').waitFor()
  await page.locator('.category-node', { hasText: 'Programming' }).waitFor()
  await page.getByRole('button', { name: 'New category' }).click()
  const categoryForm = page.locator('.category-form-card')
  await categoryForm.waitFor()
  await categoryForm.getByLabel('Name', { exact: true }).fill(SMOKE_CATEGORY_NAME)
  await categoryForm.getByLabel('Code', { exact: true }).fill(SMOKE_CATEGORY_CODE)
  const [createCategoryResponse] = await Promise.all([
    waitForApi('POST', '/categories', 201),
    waitForApi('GET', '/categories', 200),
    categoryForm.getByRole('button', { name: 'Create category' }).click(),
  ])
  created.categoryId = (await createCategoryResponse.json()).data.id
  await page.locator('.el-message', { hasText: 'Category created' }).waitFor()
  await categoryNode(SMOKE_CATEGORY_NAME).waitFor()

  await categoryNode(SMOKE_CATEGORY_NAME).getByRole('button', { name: 'Edit' }).click()
  await categoryForm.locator('.el-card__header', { hasText: 'Edit category' }).waitFor()
  const editedCategoryName = `${SMOKE_CATEGORY_NAME} Edited`
  await categoryForm.getByLabel('Name', { exact: true }).fill(editedCategoryName)
  await Promise.all([
    waitForApi('PUT', `/categories/${created.categoryId}`, 200),
    waitForApi('GET', '/categories', 200),
    categoryForm.getByRole('button', { name: 'Save changes' }).click(),
  ])
  await page.locator('.el-message', { hasText: 'Category updated' }).waitFor()
  await categoryNode(editedCategoryName).waitFor()

  await categoryNode(editedCategoryName).getByRole('button', { name: 'Add child' }).click()
  await categoryForm.getByLabel('Name', { exact: true }).fill(SMOKE_CHILD_NAME)
  await categoryForm.getByLabel('Code', { exact: true }).fill(SMOKE_CHILD_CODE)
  const [createChildResponse] = await Promise.all([
    waitForApi('POST', '/categories', 201),
    waitForApi('GET', '/categories', 200),
    categoryForm.getByRole('button', { name: 'Create category' }).click(),
  ])
  created.childCategoryId = (await createChildResponse.json()).data.id
  await categoryNode(SMOKE_CHILD_NAME).waitFor()
  await shot('phase5-categories.png')
  await page.locator('.category-manager .el-dialog__headerbtn').click()
  await page.locator('.category-manager').waitFor({ state: 'hidden' })

  step('book CRUD: create with the smoke category, search, edit')
  await page.getByRole('button', { name: 'Add book' }).click()
  const bookDialog = page.locator('.el-dialog:visible').first()
  await bookDialog.locator('.el-dialog__title', { hasText: 'Add book' }).waitFor()
  await bookDialog.getByLabel('ISBN', { exact: true }).fill(SMOKE_BOOK_ISBN)
  await bookDialog.getByLabel('Title', { exact: true }).fill(SMOKE_BOOK_TITLE)
  await bookDialog.getByLabel('Author', { exact: true }).fill('Smoke Author')
  const categoryField = bookDialog
    .locator('.el-form-item')
    .filter({ has: page.locator('label', { hasText: /^Category$/ }) })
  await categoryField.locator('.el-select__wrapper').click()
  await page
    .locator('.el-tree-node__content:visible')
    .filter({ hasText: editedCategoryName })
    .first()
    .click()
  const [createBookResponse] = await Promise.all([
    waitForApi('POST', '/books', 201),
    bookDialog.getByRole('button', { name: 'Create book' }).click(),
  ])
  created.bookId = (await createBookResponse.json()).data.id
  await page.locator('.el-message', { hasText: 'Book added to the catalogue' }).waitFor()
  await bookDialog.waitFor({ state: 'hidden' })

  await keywordInput.fill(SMOKE_BOOK_TITLE)
  await Promise.all([
    waitForApi('GET', '/books', 200),
    keywordInput.press('Enter'),
  ])
  const smokeBookRow = page.locator('.el-table__row').filter({ hasText: SMOKE_BOOK_TITLE })
  await smokeBookRow.waitFor()
  assert.match(await smokeBookRow.innerText(), new RegExp(editedCategoryName))

  await Promise.all([
    waitForApi('GET', `/books/${created.bookId}`, 200),
    smokeBookRow.getByRole('button', { name: 'Edit' }).click(),
  ])
  const editBookDialog = page.locator('.el-dialog:visible').first()
  await editBookDialog.locator('.el-dialog__title', { hasText: 'Edit book' }).waitFor()
  const editedBookTitle = `${SMOKE_BOOK_TITLE} v2`
  await editBookDialog.getByLabel('Title', { exact: true }).fill(editedBookTitle)
  await Promise.all([
    waitForApi('PUT', `/books/${created.bookId}`, 200),
    waitForApi('GET', '/books', 200),
    editBookDialog.getByRole('button', { name: 'Save changes' }).click(),
  ])
  await page.locator('.el-message', { hasText: 'Book updated' }).waitFor()
  await editBookDialog.waitFor({ state: 'hidden' })
  await page.locator('.el-table__row').filter({ hasText: editedBookTitle }).waitFor()

  step('circulation desk: lend, renew and return with remark')
  await Promise.all([waitForApi('GET', '/borrows', 200), clickMenu('Circulation desk')])
  await page.waitForURL(/\/circulation$/)
  await page.waitForSelector('.desk-card')

  const readerCard = page.locator('.desk-card').nth(0)
  await readerCard.locator('.picker-search input').fill('R202600001')
  await Promise.all([
    waitForApi('GET', '/readers', 200),
    readerCard.getByRole('button', { name: 'Find' }).click(),
  ])
  await readerCard.locator('.result-list li').first().waitFor()
  await Promise.all([
    waitForApi('GET', /^\/api\/v1\/readers\/\d+$/, 200),
    readerCard.locator('.result-list li').first().getByRole('button', { name: 'Select' }).click(),
  ])
  await readerCard.locator('.selected-entity').waitFor()
  assert.match(await readerCard.innerText(), /R202600001/)

  const bookCard = page.locator('.desk-card').nth(1)
  await bookCard.locator('.picker-search input').fill('Clean Code')
  await Promise.all([
    waitForApi('GET', '/books', 200),
    bookCard.getByRole('button', { name: 'Find' }).click(),
  ])
  await bookCard.locator('.result-list li').first().waitFor()
  await bookCard.locator('.result-list li').first().getByRole('button', { name: 'Select' }).click()
  await bookCard.locator('.selected-entity').waitFor()
  assert.match(await bookCard.innerText(), /Clean Code/)
  await shot('phase4-circulation.png')

  const [createBorrowResponse] = await Promise.all([
    waitForApi('POST', '/borrows', 201),
    page.getByRole('button', { name: 'Create loan' }).click(),
  ])
  const borrow = (await createBorrowResponse.json()).data
  await page.locator('.el-message', { hasText: 'Loan created' }).waitFor()

  await page.getByText('Loan records', { exact: true }).click()
  const recordRow = page.locator('.records-table .el-table__row:visible').filter({
    hasText: 'Clean Code',
  })
  await recordRow.first().waitFor()
  await Promise.all([
    waitForApi('PUT', `/borrows/${borrow.id}/renew`, 200),
    waitForApi('GET', '/borrows', 200),
    recordRow.first().getByRole('button', { name: 'Renew' }).click().then(
      () => page.locator('.el-message-box').waitFor().then(() =>
        page
          .locator('.el-message-box__btns')
          .getByRole('button', { name: 'Renew', exact: true })
          .click()
      )
    ),
  ])
  await page.locator('.el-message', { hasText: 'Renewed' }).waitFor()
  await page.waitForFunction(() => {
    const rows = [...document.querySelectorAll('.records-table .el-table__row')]
    return rows.some((row) => row.innerText.includes('Clean Code') && row.innerText.includes('1'))
  })

  const returnWaits = Promise.all([
    waitForApi('PUT', `/borrows/${borrow.id}/return`, 200),
    waitForApi('GET', '/borrows', 200),
  ])
  await recordRow.first().getByRole('button', { name: 'Return' }).click()
  await confirmMessageBox('Return', { promptText: 'Smoke test return' })
  await returnWaits
  await page.locator('.el-message', { hasText: 'Returned' }).waitFor()
  const returnedRow = page.locator('.records-table .el-table__row:visible').filter({
    hasText: 'Clean Code',
  })
  await page.waitForFunction(() => {
    const rows = [...document.querySelectorAll('.records-table .el-table__row')]
    return rows.some(
      (row) => row.innerText.includes('Clean Code') && row.innerText.includes('Smoke test return')
    )
  })
  assert.match(await returnedRow.first().innerText(), /Returned/)

  step('overdue and fines pages render without errors')
  await Promise.all([waitForApi('GET', '/borrows/overdue', 200), clickMenu('Overdue loans')])
  await page.waitForURL(/\/overdue$/)
  assert.equal(await page.locator('.page-header h1').innerText(), 'Overdue loans')
  await page.locator('.records-table').waitFor()

  await Promise.all([waitForApi('GET', '/fines', 200), clickMenu('Fines')])
  await page.waitForURL(/\/fines$/)
  assert.equal(await page.locator('.page-header h1').innerText(), 'Fines')
  await page.locator('.el-table').waitFor()

  step('admin signs in: reader edit + disable, then cleans up book and categories')
  await logout()
  await login('admin', SEED_PASSWORD, { apis: [['GET', '/reports/summary', 200]] })
  await Promise.all([waitForApi('GET', '/readers', 200), clickMenu('Readers')])
  await page.waitForURL(/\/readers$/)
  const readerKeyword = page.locator('input[placeholder="Name, card number, phone or email"]')
  await readerKeyword.fill(created.cardNo)
  await Promise.all([waitForApi('GET', '/readers', 200), readerKeyword.press('Enter')])
  const smokeReaderRow = page.locator('.el-table__row').filter({ hasText: created.cardNo })
  await smokeReaderRow.waitFor()

  await smokeReaderRow.getByRole('button', { name: 'Edit' }).click()
  const readerDialog = page.locator('.el-dialog:visible').first()
  await readerDialog.locator('.el-dialog__title', { hasText: 'Edit reader' }).waitFor()
  const editedReaderName = `${SMOKE_READER_NAME} Edited`
  await readerDialog.getByLabel('Name', { exact: true }).fill(editedReaderName)
  await Promise.all([
    waitForApi('PUT', `/readers/${created.readerId}`, 200),
    waitForApi('GET', '/readers', 200),
    readerDialog.getByRole('button', { name: 'Save changes' }).click(),
  ])
  await page.locator('.el-message', { hasText: 'Reader profile updated' }).waitFor()
  await readerDialog.waitFor({ state: 'hidden' })
  const editedReaderRow = page.locator('.el-table__row').filter({ hasText: editedReaderName })
  await editedReaderRow.waitFor()

  await editedReaderRow.getByRole('button', { name: 'Disable' }).click()
  const disableWaits = Promise.all([
    waitForApi('PUT', `/readers/${created.readerId}/status`, 200),
    waitForApi('GET', '/readers', 200),
  ])
  await confirmMessageBox('Disable')
  await disableWaits
  await page.locator('.el-message', { hasText: 'Reader disabled' }).waitFor()
  await page
    .locator('.el-table__row')
    .filter({ hasText: editedReaderName })
    .locator('.el-tag', { hasText: 'Disabled' })
    .waitFor()

  await Promise.all([
    waitForApi('GET', '/books', 200),
    waitForApi('GET', '/categories', 200),
    clickMenu('Catalogue'),
  ])
  await page.waitForURL(/\/books$/)
  await keywordInput.fill(editedBookTitle)
  await Promise.all([waitForApi('GET', '/books', 200), keywordInput.press('Enter')])
  const bookToDeleteRow = page.locator('.el-table__row').filter({ hasText: editedBookTitle })
  await bookToDeleteRow.waitFor()
  await bookToDeleteRow.getByRole('button', { name: 'Delete' }).click()
  const deleteBookWaits = Promise.all([
    waitForApi('DELETE', `/books/${created.bookId}`, 200),
    waitForApi('GET', '/books', 200),
  ])
  await confirmMessageBox('Delete')
  await deleteBookWaits
  await page.locator('.el-message', { hasText: 'Book deleted' }).waitFor()
  created.bookId = null
  await page.locator('.el-table__row').filter({ hasText: editedBookTitle }).waitFor({ state: 'detached' })

  await Promise.all([
    waitForApi('GET', '/categories', 200),
    page.getByRole('button', { name: 'Manage categories' }).click(),
  ])
  await page.locator('.category-manager').waitFor()
  await categoryNode(SMOKE_CHILD_NAME).waitFor()
  await categoryNode(SMOKE_CHILD_NAME).getByRole('button', { name: 'Delete' }).click()
  const deleteChildWaits = Promise.all([
    waitForApi('DELETE', `/categories/${created.childCategoryId}`, 200),
    waitForApi('GET', '/categories', 200),
  ])
  await confirmMessageBox('Delete')
  await deleteChildWaits
  await page.locator('.el-message', { hasText: 'Category deleted' }).waitFor()
  created.childCategoryId = null
  await categoryNode(SMOKE_CHILD_NAME).waitFor({ state: 'detached' })

  await categoryNode(editedCategoryName).getByRole('button', { name: 'Delete' }).click()
  const deleteParentWaits = Promise.all([
    waitForApi('DELETE', `/categories/${created.categoryId}`, 200),
    waitForApi('GET', '/categories', 200),
  ])
  await confirmMessageBox('Delete')
  await deleteParentWaits
  created.categoryId = null
  await categoryNode(editedCategoryName).waitFor({ state: 'detached' })
  await page.locator('.category-manager .el-dialog__headerbtn').click()
  await page.locator('.category-manager').waitFor({ state: 'hidden' })

  step('reader signs in and sees own records, fines and profile')
  await logout()
  await login('reader2026', SEED_PASSWORD, { apis: [['GET', '/books', 200]] })
  await page.waitForURL(/\/books$/)
  assert.equal(await page.locator('.app-menu').getByText('Circulation desk').count(), 0)
  await Promise.all([waitForApi('GET', '/borrows/my', 200), clickMenu('My borrows')])
  await page.waitForURL(/\/my-borrows$/)
  const myRow = page.locator('.records-table .el-table__row').filter({ hasText: 'Clean Code' })
  await myRow.first().waitFor()
  assert.match(await myRow.first().innerText(), /Returned/)
  assert.match(await myRow.first().innerText(), /Smoke test return/)

  await Promise.all([waitForApi('GET', '/fines/my', 200), clickMenu('My fines')])
  await page.waitForURL(/\/my-fines$/)
  assert.equal(await page.locator('.page-header h1').innerText(), 'My fines')
  await page.locator('.el-table').waitFor()

  await Promise.all([waitForApi('GET', '/auth/me', 200), clickMenu('My profile')])
  await page.waitForURL(/\/profile$/)
  await page.waitForSelector('.profile-head')
  assert.match(await page.locator('.profile-card').innerText(), /R202600001/)
  await page.waitForSelector('.el-progress')
  await shot('phase5-reader-profile.png')
  await logout()

  assert.deepEqual(pageErrors, [], `browser page errors: ${pageErrors.join('; ')}`)
  assert.deepEqual(
    unexpectedApiErrors,
    [],
    `unexpected API error responses: ${unexpectedApiErrors.join('; ')}`
  )

  step('all smoke checks passed')
} catch (error) {
  const failureShot = path.join(process.cwd(), 'e2e-failure.png')
  await page.screenshot({ path: failureShot, fullPage: true }).catch(() => {})
  console.error(`FAILED — screenshot: ${failureShot}`)
  throw error
} finally {
  await browser.close().catch(() => {})
  await teardown().catch((error) => console.error(`teardown failed: ${error.message}`))
}
