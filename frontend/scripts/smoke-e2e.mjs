/**
 * Browser smoke test for the Phase 4 journey.
 *
 * Prerequisites: backend on :8081 and Vite dev server on :5174
 *   backend:  cd backend && .\mvnw.cmd spring-boot:run
 *   frontend: cd frontend && npm run dev -- --port 5174
 *   run:      node scripts/smoke-e2e.mjs
 *
 * Optional env:
 *   E2E_BASE_URL        default http://localhost:5174
 *   E2E_BROWSER         path to Edge/Chrome (defaults to Edge on Windows)
 *   E2E_SCREENSHOT_DIR  write success screenshots into this directory
 *
 * The script creates one loan (reader R202600001, book 101) and returns it,
 * leaving a single RETURNED record behind as demo history.
 */
import assert from 'node:assert/strict'
import fs from 'node:fs'
import path from 'node:path'
import { chromium } from 'playwright-core'

const BASE = process.env.E2E_BASE_URL || 'http://localhost:5174'
const BROWSER =
  process.env.E2E_BROWSER ||
  'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe'
const SHOTS = process.env.E2E_SCREENSHOT_DIR || ''

const browser = await chromium.launch({ executablePath: BROWSER, headless: true })
const page = await browser.newPage({ viewport: { width: 1440, height: 900 } })
page.setDefaultTimeout(15000)

page.on('console', (message) => {
  if (message.type() === 'error' || message.type() === 'warning') {
    console.log(`browser ${message.type()}: ${message.text()}`)
  }
})
page.on('pageerror', (error) => console.log(`page error: ${error.message}`))
page.on('requestfailed', (request) =>
  console.log(`request failed: ${request.url()} ${request.failure()?.errorText}`)
)
page.on('response', (response) => {
  if (response.url().includes('/api/v1/')) {
    console.log(`api ${response.status()} ${response.url()}`)
  }
})

function step(message) {
  console.log(`• ${message}`)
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

async function menu(label) {
  await page.locator('.app-menu').getByText(label, { exact: true }).click()
}

async function login(username, password) {
  await page.goto(`${BASE}/login`)
  await page.fill('input[autocomplete="username"]', username)
  await page.fill('input[autocomplete="current-password"]', password)
  await page.getByRole('button', { name: 'Continue' }).click()
  await page.waitForURL((url) => !url.pathname.endsWith('/login'))
}

try {
  step('librarian signs in')
  await login('librarian01', 'ChangeMe123!')
  await page.waitForSelector('.stat-grid')
  assert.match(page.url(), /\/dashboard$/)
  assert.equal(await page.getByRole('heading', { name: 'Dashboard' }).count(), 1)
  await page.waitForFunction(() => document.querySelectorAll('canvas').length >= 1)
  step('dashboard renders six stats and charts')
  await shot('phase4-dashboard.png')

  step('catalogue search and book detail')
  await menu('Catalogue')
  await page.waitForURL(/\/books$/)
  await page.fill('input[placeholder="Title, author, ISBN, publisher"]', 'Clean')
  await page.locator('input[placeholder="Title, author, ISBN, publisher"]').press('Enter')
  await page.waitForSelector('.el-table__row')
  assert.match(await page.locator('.el-table__row').first().innerText(), /Clean Code/)
  await page.locator('.el-table__row').first().getByRole('button', { name: 'View' }).click()
  await page.waitForURL(/\/books\/101$/)
  await page.waitForSelector('.meta-grid')
  assert.match(await page.locator('.detail-title').innerText(), /Clean Code/)
  await shot('phase4-book-detail.png')
  await page.getByText('← Back to catalogue').click()
  await page.waitForURL(/\/books$/)

  step('circulation desk: find reader, find book, lend, return')
  await menu('Circulation desk')
  await page.waitForURL(/\/circulation$/)
  await page.waitForSelector('.desk-card')

  const readerCard = page.locator('.desk-card').nth(0)
  await readerCard
    .locator('input[placeholder="e.g. R202600001 or Zhang San"]')
    .fill('R202600001')
  await readerCard.getByRole('button', { name: 'Find' }).click()
  await page.waitForSelector('.result-list li')
  await page.locator('.result-list li').first().getByRole('button', { name: 'Select' }).click()
  await page.waitForSelector('.selected-entity')
  assert.match(await page.locator('.desk-card').nth(0).innerText(), /Zhang San/)

  const bookCard = page.locator('.desk-card').nth(1)
  await bookCard.locator('input[placeholder="Title, author or ISBN"]').fill('Clean Code')
  await bookCard.getByRole('button', { name: 'Find' }).click()
  await page.waitForSelector('.result-list li')
  await page.locator('.result-list li').first().getByRole('button', { name: 'Select' }).click()
  await page.waitForSelector('.selected-entity')
  assert.match(await page.locator('.desk-card').nth(1).innerText(), /Clean Code/)

  await shot('phase4-circulation.png')
  await page.getByRole('button', { name: 'Create loan' }).click()
  await page.locator('.el-message', { hasText: 'Loan created' }).waitFor()

  step('return the loan (records tab)')
  await page.getByText('Loan records', { exact: true }).click()
  const firstRecord = page.locator('.records-table .el-table__row:visible').first()
  await firstRecord.waitFor()
  assert.match(await firstRecord.innerText(), /Clean Code/)
  await firstRecord.getByRole('button', { name: 'Return' }).click()
  await page.waitForSelector('.el-message-box')
  await page.locator('.el-message-box input').fill('Smoke test return')
  await page.locator('.el-message-box__btns').getByRole('button', { name: 'Return' }).click()
  await page.locator('.el-message', { hasText: 'Returned' }).waitFor()

  step('readers directory renders')
  await menu('Readers')
  await page.waitForURL(/\/readers$/)
  await page.fill('input[placeholder="Name, card number, phone or email"]', 'R202600001')
  const readersResponse = page.waitForResponse(
    (response) =>
      response.url().includes('/api/v1/readers?keyword=R202600001') &&
      response.status() === 200
  )
  await page.locator('input[placeholder="Name, card number, phone or email"]').press('Enter')
  await readersResponse
  await page.locator('.el-table').getByText('Zhang San').waitFor()
  assert.match(await page.locator('.el-table__row').first().innerText(), /Zhang San/)

  step('guard blocks staff pages after sign-out')
  await page.evaluate(() => window.localStorage.clear())
  await page.goto(`${BASE}/dashboard`)
  await page.waitForURL(/\/login/)
  assert.match(page.url(), /redirect=/)
  assert.match(page.url(), /dashboard/)

  step('reader signs in and sees own records and profile')
  await login('reader2026', 'ChangeMe123!')
  await page.waitForURL(/\/books$/)
  assert.equal(await page.locator('.app-menu').getByText('Circulation desk').count(), 0)
  await menu('My borrows')
  await page.waitForURL(/\/my-borrows$/)
  await page.waitForSelector('.records-table .el-table__row')
  assert.match(await page.locator('.records-table .el-table__row').first().innerText(), /Clean Code/)
  assert.match(await page.locator('.records-table .el-table__row').first().innerText(), /RETURNED/)

  await menu('My profile')
  await page.waitForURL(/\/profile$/)
  await page.waitForSelector('.profile-head')
  assert.match(await page.locator('.profile-card').innerText(), /R202600001/)
  await page.waitForSelector('.el-progress')
  step('reader portal renders')

  step('all Phase 4 browser checks passed')
} catch (error) {
  const failureShot = path.join(process.cwd(), 'e2e-failure.png')
  await page.screenshot({ path: failureShot, fullPage: true }).catch(() => {})
  console.error(`FAILED — screenshot: ${failureShot}`)
  throw error
} finally {
  await browser.close()
}
