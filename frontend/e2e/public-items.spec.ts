import { test, expect, type Page, type Route } from '@playwright/test'

const envelope = (data: unknown) => JSON.stringify({ code: 'OK', message: '成功', data, traceId: 'e2e-mock' })
const notFound = JSON.stringify({ code: 'NOT_FOUND', message: '信息不存在', data: null, traceId: 'e2e-mock' })

const oldState = new Date(Date.now() - 8 * 24 * 60 * 60 * 1000).toISOString()
const found = {
  id: 'found-1', type: 'found', category: '电子产品', time: '2026-12-30T08:00:00+08:00',
  location: '图书馆', summary: '黑色耳机', status: 'PUBLISHED', updatedAt: '2026-12-30T09:00:00+08:00',
}
const lost = {
  id: 'lost-1', type: 'lost', category: '证件', time: '2026-12-29T08:00:00+08:00',
  location: '食堂', summary: '校园卡遗失', status: 'SEARCHING', updatedAt: '2026-12-29T09:00:00+08:00',
}

async function mockPublicApi(page: Page) {
  await page.route('**/api/v1/auth/me', route => route.fulfill({
    status: 401, contentType: 'application/json',
    body: JSON.stringify({ code: 'AUTH_REQUIRED', message: '请先登录', data: null, traceId: 'e2e-mock' }),
  }))
  await page.route('**/api/v1/public/items**', async (route: Route) => {
    const url = new URL(route.request().url())
    if (url.pathname === '/api/v1/public/items') {
      const onlyElectronics = url.searchParams.get('category') === '电子产品'
      const items = onlyElectronics ? [found] : [found, lost]
      return route.fulfill({ status: 200, contentType: 'application/json', body: envelope({
        items, page: 1, pageSize: 10, total: items.length,
      }) })
    }
    if (url.pathname === '/api/v1/public/items/found-1') {
      return route.fulfill({ status: 200, contentType: 'application/json', body: envelope({
        ...found, custody: { state: 'NOT_RECEIVED' }, images: [],
      }) })
    }
    const oldCustody: Record<string, string> = {
      stateUpdatedAt: oldState, storagePoint: '图书馆服务台', pickupLocation: '二楼服务台',
      serviceHours: '08:00-17:00', pickupHint: '请携带有效证明',
    }
    if (url.pathname === '/api/v1/public/items/found-2') {
      return route.fulfill({ status: 200, contentType: 'application/json', body: envelope({
        ...found, id: 'found-2', custody: { ...oldCustody, state: 'DISPUTED' },
      }) })
    }
    if (url.pathname === '/api/v1/public/items/found-3') {
      return route.fulfill({ status: 200, contentType: 'application/json', body: envelope({
        ...found, id: 'found-3', custody: { ...oldCustody, state: 'CLAIMED' },
      }) })
    }
    if (url.pathname === '/api/v1/public/items/found-4') {
      return route.fulfill({ status: 200, contentType: 'application/json', body: envelope({
        ...found, id: 'found-4', custody: { ...oldCustody, state: 'DISPOSED' },
      }) })
    }
    return route.fulfill({ status: 404, contentType: 'application/json', body: notFound })
  })
}

test('anonymous visitors can search and open a public item on mobile (UI with mocked public API)', async ({ page }) => {
  await page.setViewportSize({ width: 375, height: 812 })
  await mockPublicApi(page)
  await page.goto('/items')
  await expect(page.getByRole('heading', { name: '找一找' })).toBeVisible()
  await expect(page.getByText('黑色耳机')).toBeVisible()
  expect(await page.evaluate(() => document.body.scrollWidth <= innerWidth)).toBe(true)

  await page.getByLabel('物品类别').selectOption('电子产品')
  await page.getByRole('button', { name: '检索', exact: true }).click()
  await expect(page.getByText('黑色耳机')).toBeVisible()
  await page.getByRole('link', { name: '黑色耳机' }).click()

  await expect(page.getByRole('heading', { name: '黑色耳机' })).toBeVisible()
  await expect(page.getByText('未确认接收', { exact: true })).toBeVisible()
  await expect(page.getByText('已入库')).toHaveCount(0)
  await expect(page.locator('.item-images img')).toHaveCount(0)
  await expect(page.getByRole('link', { name: /归属证明指引/ })).toBeVisible()
})

test('stale reminder is independent from pickup guidance and terminal states hide pickup steps', async ({ page }) => {
  await mockPublicApi(page)
  for (const [id, label] of [['found-2', '争议待复核'], ['found-3', '已领取'], ['found-4', '已处置']] as const) {
    await page.goto(`/items/${id}`)
    await expect(page.getByText(label, { exact: true })).toBeVisible()
    await expect(page.getByText('状态可能已变化，请查询已核实的暂存点服务信息。', { exact: true })).toBeVisible()
    await expect(page.getByText('领取地点：', { exact: false })).toHaveCount(0)
    await expect(page.getByText('暂存点：', { exact: false })).toHaveCount(0)
    await expect(page.getByText('服务时段：', { exact: false })).toHaveCount(0)
    await expect(page.getByText('已入库')).toHaveCount(0)
  }
})

test('long unbroken text does not overflow the public list or detail on mobile', async ({ page }) => {
  await page.setViewportSize({ width: 375, height: 812 })
  await page.route('**/api/v1/auth/me', route => route.fulfill({
    status: 401, contentType: 'application/json',
    body: JSON.stringify({ code: 'AUTH_REQUIRED', message: '请先登录', data: null, traceId: 'e2e-mock' }),
  }))
  const longText = 'A'.repeat(65)
  const longItem = {
    id: 'long-1', type: 'found', category: '电子产品', time: '2026-12-30T08:00:00+08:00',
    location: longText, summary: longText, status: 'PUBLISHED', updatedAt: '2026-12-30T09:00:00+08:00',
  }
  await page.route('**/api/v1/public/items**', route => {
    const url = new URL(route.request().url())
    if (url.pathname === '/api/v1/public/items') {
      return route.fulfill({ status: 200, contentType: 'application/json', body: envelope({
        items: [longItem], page: 1, pageSize: 10, total: 1,
      }) })
    }
    if (url.pathname === '/api/v1/public/items/long-1') {
      return route.fulfill({ status: 200, contentType: 'application/json', body: envelope({
        ...longItem, custody: { state: 'NOT_RECEIVED' }, images: [],
      }) })
    }
    return route.fulfill({ status: 404, contentType: 'application/json', body: notFound })
  })
  await page.goto('/items')
  await expect(page.getByRole('link', { name: longText, exact: true })).toBeVisible()
  expect(await page.evaluate(() => document.body.scrollWidth <= innerWidth)).toBe(true)
  await page.getByRole('link', { name: longText, exact: true }).click()
  await expect(page.getByRole('heading', { name: longText, exact: true })).toBeVisible()
  expect(await page.evaluate(() => document.body.scrollWidth <= innerWidth)).toBe(true)
})
