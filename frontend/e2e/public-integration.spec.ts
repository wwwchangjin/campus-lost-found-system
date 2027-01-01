import { test, expect, type Page } from '@playwright/test'

async function loginStudent(page: Page) {
  await page.goto('/login')
  await page.getByLabel('账号', { exact: true }).fill('dev-student')
  await page.getByLabel('口令', { exact: true }).fill(process.env.DEV_PASSWORD!)
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await page.getByRole('link', { name: '发布寻物' }).waitFor()
}

test('private version is owner-only and a published lost post is searchable with its public image', async ({ page }) => {
  const marker = 'M1集成检索-' + Date.now().toString(36).replace(/\d/g, digit => String.fromCharCode(97 + Number(digit)))
  await loginStudent(page)

  await page.getByRole('link', { name: '发布寻物' }).click()
  await page.getByLabel('物品类别').selectOption('学习')
  await page.getByLabel('遗失时间').fill('2025-03-01T12:15')
  await page.getByLabel('遗失地点').fill('东区教室')
  await page.getByLabel('公开描述').fill(marker)
  const png = await page.evaluate(() => document.createElement('canvas').toDataURL().split(',')[1])
  await page.getByLabel('物品配图').setInputFiles({
    name: 'm1-public.png', mimeType: 'image/png', buffer: Buffer.from(png, 'base64'),
  })
  await page.getByRole('checkbox', { name: '已核对图片', exact: false }).check()
  await page.getByRole('button', { name: '发布寻物信息' }).click()
  await expect(page.getByRole('status')).toContainText('寻找中')

  const listed = await (await page.request.get('/api/v1/public/items?keyword=' + encodeURIComponent(marker))).json()
  const id = listed.data.items[0].id
  expect(listed.data.items[0].summary).toBe(marker)

  // 本人登录时：详情显示版本和公开配图。
  await page.goto('/items/' + id)
  await expect(page.getByRole('heading', { name: marker, exact: true })).toBeVisible()
  await expect(page.getByText(/当前版本：/)).toBeVisible()
  await expect(page.locator('.item-images img')).toHaveCount(1)
  await page.waitForFunction(() => {
    const image = document.querySelector('.item-images img') as HTMLImageElement | null
    return Boolean(image && image.complete && image.naturalWidth > 0)
  })

  // 清除会话后：匿名检索、打开详情，仍能看到公开配图，但看不到本人版本。
  await page.context().clearCookies()
  await page.goto('/items')
  await page.getByLabel('物品类别').selectOption('学习')
  await page.getByLabel('关键词').fill(marker)
  await page.getByRole('button', { name: '检索', exact: true }).click()
  await expect(page.getByRole('link', { name: marker, exact: true })).toBeVisible()
  await page.getByRole('link', { name: marker, exact: true }).click()
  await expect(page.getByRole('heading', { name: marker, exact: true })).toBeVisible()
  await expect(page.getByText(/当前版本：/)).toHaveCount(0)
  await expect(page.locator('.item-images img')).toHaveCount(1)
  await page.waitForFunction(() => {
    const image = document.querySelector('.item-images img') as HTMLImageElement | null
    return Boolean(image && image.complete && image.naturalWidth > 0)
  })
})
