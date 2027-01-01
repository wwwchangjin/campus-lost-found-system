import { test, expect, type Page } from '@playwright/test'

async function login(page: Page, identity: string) {
  await page.goto('/login')
  await page.getByLabel('账号', { exact: true }).fill(identity)
  await page.getByLabel('口令', { exact: true }).fill(process.env.DEV_PASSWORD!)
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await expect(page.getByRole('heading', {name: '当前权限'})).toBeVisible()
}

test('HTTPS, role change, audit and logout', async ({page}) => {
  await login(page, 'dev-admin')
  const session = (await page.context().cookies()).find(c => c.name === 'JSESSIONID')
  expect(session).toMatchObject({ secure: true, httpOnly: true, sameSite: 'Lax' })
  await page.getByRole('link', { name: '角色管理' }).click()
  const row = page.locator('.row').filter({ hasText: '陈同学' })
  const marker = '浏览器验收-' + Date.now()
  async function toggleStaff(checked: boolean) {
    await row.getByText('调整角色').click()
    await page.getByLabel('暂存点工作人员').setChecked(checked)
    await page.getByLabel('变更理由').fill(marker + (checked ? '授予' : '撤销'))
    await page.getByText('确认变更').click()
    await expect(page.getByRole('dialog')).toBeHidden()
    await expect(row).toBeVisible()
  }
  await toggleStaff(true)
  await expect(row).toContainText('暂存点工作人员')
  await toggleStaff(false)
  await expect(row).not.toContainText('暂存点工作人员')
  await page.getByRole('link', { name: '审计记录' }).click()
  await expect(page.getByText(marker + '撤销', {exact: false})).toBeVisible()
  await page.getByRole('button', {name:'退出登录'}).click()
  await expect(page).toHaveURL(/\/login$/)
  expect((await page.request.get('/api/v1/auth/me')).status()).toBe(401)
})

test('student on mobile cannot open the admin workspace', async ({page}) => {
  await page.setViewportSize({width:375, height:812})
  await login(page, 'dev-student')
  await page.goto('/admin/users')
  await expect(page.getByRole('heading', {name: '当前权限'})).toBeVisible()
  await expect(page.getByText('角色管理')).toHaveCount(0)
  expect(await page.evaluate(() => document.body.scrollWidth <= innerWidth)).toBe(true)
  expect((await page.request.get('/api/v1/admin/users')).status()).toBe(403)
})
