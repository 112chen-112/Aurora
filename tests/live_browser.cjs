// End-to-end check against the isolated course demo. No request interception.
const { chromium } = require('playwright')
const assert = require('node:assert/strict')
const path = require('node:path')
const base = 'http://127.0.0.1:5173'

async function run() {
  const browser = await chromium.launch({ headless: true, executablePath: chromium.executablePath() })
  const page = await browser.newPage({ viewport: { width: 1440, height: 960 }, locale: 'zh-CN' })
  page.setDefaultTimeout(16000)
  const failures = []
  const calls = []
  page.on('pageerror', e => failures.push(e.message))
  page.on('response', response => {
    const { pathname } = new URL(response.url())
    if (!pathname.startsWith('/api/')) return
    calls.push(pathname)
    if (!response.ok()) failures.push(pathname + ' ' + response.status())
  })
  const button = name => page.getByRole('button', { name, exact: true }).last()
  const text = value => page.getByText(value, { exact: true }).first()
  const shot = async name => {
    if (!process.env.AURORA_EVIDENCE) return
    await page.evaluate(() => document.fonts.ready)
    await page.screenshot({ path: path.join(process.env.AURORA_EVIDENCE, name + '.png'), animations: 'disabled' })
  }
  try {
    await page.goto(base + '/discover')
    await text('傍晚的图书馆').waitFor()
    await text('数据库复习清单').waitFor()
    await shot('01-发现页')
    await button('登录').click()
    await page.getByPlaceholder('输入手机号').fill('19900000101')
    await page.getByPlaceholder('输入密码').fill('Aurora2026!')
    await page.getByRole('checkbox').check()
    await button('登录').click()
    await text('互动分析').waitFor()
    const card = page.locator('.note-card').filter({ hasText: '傍晚的图书馆' }).first()
    await card.locator('img').first().click()
    await text('日落时西侧窗边的光线最适合拍照。').waitFor()
    await text('西侧阅览室几点能看到日落？').waitFor()
    await text('我上周五点到，正好赶上。').waitFor()
    await text('登录成功').waitFor({ state: 'hidden' })
    await shot('02-正文与评论')
    await page.mouse.click(14, 200)
    await text('互动分析').click()
    await page.getByText(/已核对.*未发现差异/).waitFor()
    await button('刷新数据').click()
    await page.getByText(/已核对.*未发现差异/).waitFor()
    await button('刷新数据').waitFor()
    await shot('03-互动分析')
    for (const route of ['/api/auth/login', '/api/user/user/profile', '/api/note/note/detail',
                         '/api/comment/comment/list', '/api/note/analytics/overview']) {
      assert(calls.includes(route), route)
    }
    assert.deepEqual(failures, [])
    console.log('PASS live Vue login, profile, note detail, comments, reply and interaction totals')
  } catch (error) {
    console.error('API paths', calls, 'errors', failures)
    throw error
  } finally {
    await browser.close()
  }
}
run().catch(error => { console.error(error); process.exitCode = 1 })
