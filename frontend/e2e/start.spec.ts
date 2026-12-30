import { expect, test } from '@playwright/test'

test('HTTPS serving and reverse proxy', async ({ page }) => {
  await page.goto('/')
  await expect(page.getByRole('heading', {name:'校园失物招领'})).toBeVisible()
  const response = await page.request.get('/api/v1/auth/me', { headers: {Accept:'application/json'} })
  expect(response.status()).toBe(401)
})
