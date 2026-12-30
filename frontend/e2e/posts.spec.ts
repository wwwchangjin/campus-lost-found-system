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

test('拾物提交不公开独有特征，不提前入库', async ({ page }) => {
  await student(page)
  await page.getByRole('link', { name:'登记拾物' }).click()
  await page.getByLabel('物品类别').selectOption('电子产品')
  await page.getByLabel('发现时间').fill('2025-01-01T13:15')
  await page.getByLabel('发现地点').fill('体育馆')
  await page.getByLabel('公开描述').fill('黑色耳机')
  await page.getByLabel('独有特征').fill('内侧有蓝色标记')
  await page.getByRole('button', { name:'提交拾物登记' }).click()
  await expect(page.getByRole('status')).toContainText('待核验')
  await expect(page.getByRole('status')).toContainText('登记不代表实物已入库')
  await expect(page.getByRole('status')).not.toContainText('内侧有蓝色标记')
})
