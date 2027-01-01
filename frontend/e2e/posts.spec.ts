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

async function foundForm(page: Page) {
  await student(page)
  await page.getByRole('link', { name:'登记拾物' }).click()
  await page.getByLabel('物品类别').selectOption('电子产品')
  await page.getByLabel('发现时间').fill('2025-01-01T13:15')
  await page.getByLabel('发现地点').fill('体育馆')
  await page.getByLabel('公开描述').fill('黑色耳机')
  await page.getByLabel('独有特征').fill('内侧有蓝色标记')
  const png = await page.evaluate(() => document.createElement('canvas').toDataURL().split(',')[1])
  await page.getByLabel('物品配图').setInputFiles({
    name:'photo.png', mimeType:'image/png', buffer:Buffer.from(png, 'base64'),
  })
  await expect(page.getByText('保留图片将只登记', { exact:false })).toBeVisible()
}

test('移除图片，修正独有特征后允许访客查阅纯文字', async ({ page, request }) => {
  await foundForm(page)
  await page.getByRole('button', {name:'移除全部图片'}).click()
  await expect(page.getByLabel('物品配图')).toHaveValue('')
  const submit = page.getByRole('button', {name:'提交拾物登记'})
  await page.getByLabel('公开描述').fill('黑色耳机，蓝色标记')
  await submit.click()
  await expect(page.getByRole('alert')).toContainText('独有特征')
  await page.getByLabel('公开描述').fill('黑色耳机')
  await submit.click()
  await expect(page.getByRole('status')).toContainText('已公开')
  await expect(page.getByRole('status')).toContainText('登记不代表实物已入库')
  await expect(page.getByRole('status')).not.toContainText('内侧有蓝色标记')
  const list = await request.get('/api/v1/public/items', {params:{type:'found', keyword:'黑色耳机', location:'体育馆'}})
  const data = (await list.json()).data
  expect(data.items[0].summary).toBe('黑色耳机')
  const item = (await (await request.get('/api/v1/public/items/' + data.items[0].id)).json()).data
  expect(item.custody.state).toBe('NOT_RECEIVED')
  expect(item.images).toEqual([])
  expect(JSON.stringify([item, data])).not.toMatch(/privateFeatures|蓝色标记/)
})

test('带图仅登记，访客不能获取详情或文件', async ({ page, request }) => {
  await foundForm(page)
  await page.getByLabel('公开描述').fill('浅灰色头戴式耳机')
  await page.getByRole('checkbox', {name:'已核对图片', exact:false}).check()
  const upload = page.waitForResponse(r => r.url().endsWith('/api/v1/files') && r.status() === 201)
  const creation = page.waitForResponse(r => r.url().endsWith('/api/v1/found-posts') && r.status() === 201)
  await page.getByRole('button', {name:'仅登记，暂不公开'}).click()
  const file = (await (await upload).json()).data
  const item = (await (await creation).json()).data
  expect(item.status).toBe('PENDING_VERIFY')
  expect(item.publicPreview).toBeNull()
  await expect(page.getByRole('status')).toContainText('已登记，暂未公开')
  const list = await request.get('/api/v1/public/items', {params:{keyword:'浅灰色头戴式耳机'}})
  expect((await list.json()).data.total).toBe(0)
  expect((await request.get('/api/v1/public/items/' + item.id)).status()).toBe(404)
  expect((await request.get('/api/v1/files/' + file.fileId + '/content')).status()).toBe(404)
})

test('我的寻物从本人版本保存，找回后不再出现在默认检索中', async ({ page }) => {
  await student(page)
  await page.getByRole('link', { name:'发布寻物' }).click()
  await page.getByLabel('物品类别').selectOption('学习')
  await page.getByLabel('遗失时间').fill('2025-02-01T13:15')
  await page.getByLabel('遗失地点').fill('东区教室')
  await page.getByLabel('公开描述').fill('橙色封面笔记本')
  await page.getByRole('button', { name:'发布寻物信息' }).click()
  await page.getByRole('link', { name:'管理我的寻物信息' }).click()
  await page.getByRole('article').filter({ hasText:'橙色封面笔记本' }).first().getByRole('button').click()
  await page.getByLabel('公开描述').fill('橙色封面线圈笔记本')
  await page.getByLabel('寻找状态').selectOption('FOUND')
  await page.getByRole('button', { name:'保存修改' }).click()
  await expect(page.getByRole('status')).toContainText('保存成功 · 已找回')
  await expect(page.getByRole('article').first()).toContainText('橙色封面线圈笔记本')
  const data = await (await page.request.get('/api/v1/public/items?keyword=' + encodeURIComponent('橙色封面线圈笔记本'))).json()
  expect(data.data.total).toBe(0)
})
