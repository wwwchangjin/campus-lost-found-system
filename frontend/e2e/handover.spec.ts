import { test, expect, type Page } from '@playwright/test'

async function loginStaff(page: Page) {
  await page.getByLabel('账号', {exact:true}).fill('dev-staff')
  await page.getByLabel('口令', {exact:true}).fill(process.env.DEV_PASSWORD!)
  await page.getByRole('button', {name:'登录', exact:true}).click()
  await page.getByRole('link', {name:'实物交付'}).click()
}

test('a staff member checks the recipient before confirming the physical handover', async ({page}) => {
  await page.setViewportSize({width: 375, height: 812})
  await page.goto('/')
  await loginStaff(page)
  const cup = page.getByRole('article').filter({hasText:'M2-093-001'})
  const unverified = page.getByRole('article').filter({hasText:'M2-093-002'})
  await expect(unverified).toContainText('已入库')
  await expect(unverified.getByRole('button')).toHaveCount(0)
  await expect(page.getByText('M2-093-003')).toHaveCount(0)
  await expect(cup).toContainText('已入库')
  await cup.getByRole('button', {name:'登记交付'}).click()
  const confirm = page.getByRole('button', {name:'确认已交付'})
  await expect(confirm).toBeDisabled()
  await page.getByLabel('已核对领取人身份').check()
  await expect(confirm).toBeDisabled()
  await page.getByLabel('实物已交给领取人').check()
  await confirm.click()
  await expect(cup).toContainText('已领取')
  await page.reload()
  await expect(cup).toContainText('经手人')
  await expect(cup.getByRole('button')).toHaveCount(0)
  expect(await page.evaluate(() => document.body.scrollWidth <= innerWidth)).toBe(true)
})

test('staff verify the original handover after losing the 201 response and their session', async ({page}) => {
  const attempts: { url: string; key: string; body: string | null }[] = []
  const results: { handoverId: string; handedOverAt: string; handedOverBy: string }[] = []
  await page.route('**/api/v1/custody-records/*/handover', async route => {
    const request = route.request()
    expect(request.method()).toBe('POST')
    attempts.push({ url: request.url(), key: request.headers()['idempotency-key'], body: request.postData() })
    const response = await route.fetch()
    expect(response.status()).toBe(201)
    results.push((await response.json()).data)
    if (results.length === 1) await route.abort('failed')
    else await route.fulfill({ response })
  })

  await page.goto('/handover')
  await loginStaff(page)
  const umbrella = page.getByRole('article').filter({ hasText: 'M2-093-004' })
  const register = umbrella.getByRole('button', { name: '登记交付' })
  const verify = umbrella.getByRole('button', { name: '核实原结果' })
  await register.click()
  await page.getByLabel('已核对领取人身份').check()
  await page.getByLabel('实物已交给领取人').check()
  await page.getByRole('button', { name: '确认已交付' }).click()
  await expect(umbrella).toContainText('已领取')
  await expect(umbrella).toContainText('切勿重复交付')
  await expect(verify).toBeEnabled()
  await expect(register).toHaveCount(0)

  await page.context().clearCookies()
  await page.reload()
  await loginStaff(page)
  await expect(verify).toBeEnabled()
  expect(attempts).toHaveLength(1)
  expect(attempts[0].key).toBeTruthy()
  expect(JSON.parse(attempts[0].body!)).toEqual({
    claimId: null, verificationMethod: '校园卡+特征核对', recipientChecked: true, secondConfirm: true,
  })
  await verify.click()
  const receipt = page.getByRole('status')
  await expect(receipt).toContainText('已核实原交付结果')
  expect(attempts).toHaveLength(2)
  expect(attempts[1]).toEqual(attempts[0])
  expect(results[1]).toEqual(results[0])
  await expect(receipt).toContainText(results[0].handoverId)
  await expect(receipt).toContainText(results[0].handedOverBy)
  await expect(receipt.locator('time')).toHaveAttribute('datetime', results[0].handedOverAt)
  await expect(umbrella.getByRole('button')).toHaveCount(0)
  await page.reload()
  await expect(umbrella).toContainText('已领取')
  await expect(umbrella.getByRole('button')).toHaveCount(0)
  expect(attempts).toHaveLength(2)
})

test('a key conflict stops retries and directs staff to the administrator even after reload', async ({page}) => {
  const keys: string[] = []
  await page.route('**/api/v1/custody-records/handover-summaries', route => route.fulfill({
    json: { data: [{ custodyRecordId: 'conflict-case', registrationNo: 'M2-conflict', itemName: '笔记本',
      status: 'IN_STORAGE', canHandover: true, verificationMethod: '校园卡+特征核对' }] },
  }))
  await page.route('**/api/v1/custody-records/conflict-case/handover', route => {
    keys.push(route.request().headers()['idempotency-key'])
    return keys.length === 1 ? route.abort('failed') : route.fulfill({
      status: 409, json: { code: 'IDEMPOTENCY_CONFLICT', message: '原请求冲突' },
    })
  })
  await page.goto('/handover')
  await loginStaff(page)
  const item = page.getByRole('article').filter({ hasText: 'M2-conflict' })
  await item.getByRole('button', { name: '登记交付' }).click()
  await page.getByLabel('已核对领取人身份').check()
  await page.getByLabel('实物已交给领取人').check()
  await page.getByRole('button', { name: '确认已交付' }).click()
  await item.getByRole('button', { name: '核实原结果' }).click()
  await expect(item).toContainText('联系管理员核对经手记录')
  await expect(item.getByRole('button')).toHaveCount(0)
  await page.reload()
  await expect(item).toContainText('切勿换键重交')
  await expect(item.getByRole('button')).toHaveCount(0)
  expect(keys[0]).toBeTruthy()
  expect(keys).toEqual([keys[0], keys[0]])
})
