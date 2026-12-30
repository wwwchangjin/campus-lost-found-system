import { test, expect, type Page } from '@playwright/test'

async function student(page: Page) {
  await page.goto('/login')
  await page.getByLabel('账号', { exact:true }).fill('dev-student')
  await page.getByLabel('口令', { exact:true }).fill(process.env.DEV_PASSWORD!)
  await page.getByRole('button', { name:'登录', exact:true }).click()
  await page.getByRole('link', { name:'发布寻物' }).waitFor()
}

test('发布寻物先遮蔽，修正后可查', async ({ page }) => {
  await student(page)
  await page.getByRole('link', { name:'发布寻物' }).click()
  await page.getByLabel('物品类别').selectOption('生活用品')
  await page.getByLabel('遗失时间').fill('2025-01-01T13:15')
  await page.getByLabel('公开描述').fill('测试 000000000000000000')
  const submit = page.getByRole('button', { name:'发布寻物信息' })
  await submit.click()
  await expect(page.getByRole('alert')).toContainText('遗失地点必填')
  await page.getByLabel('遗失地点').fill('图书馆')
  await submit.click()
  await expect(page.getByRole('alert')).toContainText('遮蔽')
  await page.getByLabel('公开描述').fill('蓝色折伞')
  await submit.click()
  await expect(page.getByRole('status')).toContainText('寻找中')
  const data = await (await page.request.get('/api/v1/public/items?keyword=' + encodeURIComponent('蓝色折伞'))).json()
  expect(data.data.items[0].summary).toBe('蓝色折伞')
})
