// Run after building the frontend. All traffic stays within Playwright's request fixtures.
const { chromium } = require('playwright')
const assert = require('node:assert/strict')
const path = require('node:path')
const dist = path.resolve(__dirname, '../frontend/dist')

async function run() {
  const browser = await chromium.launch({ headless: true, executablePath: chromium.executablePath() })
  const page = await browser.newPage({ viewport: { width: 1440, height: 960 } })
  page.setDefaultTimeout(6000)
  const errors = []
  const calls = []
  const author = { userId: '101', nickname: '星野', noteTotal: 1, collectTotal: 0 }
  const note = {
    id: '92345678901234567', title: '傍晚的图书馆', creatorId: '101', nickname: '星野',
    type: 0, cover: '/campus/201.svg', liked: false, likeTotal: 2
  }
  const other = { ...note, id: '202', title: '自习室选座指南', creatorId: '102', cover: '/campus/202.svg' }
  let deleted = false
  let deletedReply = false
  let commentLiked = true
  let rejectLike = true
  let failList = true
  let pending = true
  const profiles = [author, { userId: '102', nickname: '云帆' }]
  page.on('pageerror', err => errors.push(err.message))
  await page.route('**/*', async route => {
    const request = route.request()
    const { pathname, hostname } = new URL(request.url())
    if (hostname !== 'aurora.test') return route.abort()
    if (!pathname.startsWith('/api/')) {
      const file = path.resolve(dist, path.extname(pathname) ? '.' + pathname : 'index.html')
      if (!file.startsWith(dist + path.sep)) return route.abort()
      return route.fulfill({ path: file })
    }
    const api = pathname.slice(4)
    const body = request.headers()['content-type']?.includes('json') ? request.postDataJSON() : null
    const token = request.headers().authorization
    calls.push({ api, body, token })
    const ok = (data, extra = {}) => route.fulfill({ json: { success: true, data, ...extra } })
    const fail = () => route.fulfill({ json: { success: false, message: '测试请求失败' } })
    const list = rows => ok(rows, { pageNo: 1, totalCount: rows.length, totalPage: rows.length ? 1 : 0 })
    switch (api) {
      case '/note/channel/list': return ok([{ id: 1, name: '校园生活' }])
      case '/note/topic/list': return ok(body.keyword === '学习' ? [{ id: '12', name: '学习交流' }] : [])
      case '/note/discover/note/list':
        if (failList) { failList = false; return fail() }
        return list(deleted ? [other] : [note, other])
      case '/auth/login': return ok('fixture-token')
      case '/user/user/profile': return ok(profiles.find(p => p.userId === body?.userId) || author)
      case '/note/profile/note/list': return list([note])
      case '/note/note/detail': {
        const row = body.id === note.id ? note : other
        return ok({ ...row, imgUris: [row.cover], creatorName: row.nickname,
          content: '这里有窗景', collectTotal: 0, commentTotal: 0, topics: [{ name: '校园生活', id: 11 }] })
      }
      case '/note/note/isLikedAndCollectedData': return ok({ isLiked: note.liked, isCollected: false, following: false })
      case '/search/search/note':
      case '/search/search/user': {
        const totalCount = Number(body.keyword)
        const start = (body.pageNo - 1) * 10
        const data = Array.from({ length: Math.min(10, totalCount - start) }, (_, i) => {
          const id = String(500 + start + i)
          return api.endsWith('/user')
            ? { ...author, userId: id, nickname: '用户' + id }
            : { ...note, noteId: id, title: '笔记' + id }
        })
        return ok(data, { pageNo: body.pageNo, totalCount, pageSize: 10, totalPage: Math.ceil(totalCount / 10) })
      }
      case '/comment/comment/unlike':
        if (!commentLiked) return fail()
        commentLiked = false
        return ok()
      case '/comment/comment/like':
        if (commentLiked) return fail()
        commentLiked = true
        return ok()
      case '/comment/comment/list': return list([{
        commentId: '301', userId: '102', nickname: '云帆', content: '几点看日落？', childCommentTotal: deletedReply ? 0 : 1, liked: commentLiked, likeTotal: commentLiked ? 2 : 1,
        firstReplyComment: deletedReply ? null : { commentId: '302', userId: '101', nickname: '星野', content: '下午五点', likeTotal: 0 }
      }])
      case '/relation/relation/follow':
      case '/relation/relation/unfollow': return ok()
      case '/comment/comment/delete':
        deletedReply = true
        return ok({ deletedIds: ['302'], commentTotal: 1 })
      case '/comment/comment/publish': return ok('51234567890123456')
      case '/note/note/like':
        if (rejectLike) { rejectLike = false; return fail() }
        note.liked = true
        note.likeTotal++
        return ok()
      case '/note/note/unlike':
        note.liked = false
        note.likeTotal--
        return ok()
      case '/note/note/collect': return ok()
      case '/note/note/update': note.title = body.title; return ok()
      case '/note/note/delete': deleted = true; return ok()
      case '/oss/file/upload': return ok('/campus/201.svg')
      case '/note/note/publish': return ok('300')
      case '/note/analytics/overview': {
        const row = { note_id: 202, title: other.title, author: '云帆', likes: 3, collections: 2, comments: 4,
          saved_likes: 2, saved_collections: 2, saved_comments: 4, result: '待核对' }
        const response = ok({ totals: { notes: 1, likes: 3, collections: 2, comments: 4, pending: Number(pending) },
          topics: [{ name: '学习交流', total: 1 }, { name: '社团活动', total: 0 }], ranking: [row], pending: pending ? [row] : [] })
        pending = false
        return response
      }
      default: errors.push('Unexpected request ' + api); return fail()
    }
  })
  const exact = text => page.getByText(text, { exact: true })
  const last = suffix => calls.findLast(c => c.api.endsWith(suffix))
  const button = name => page.getByRole('button', { name, exact: true }).last()
  try {
    await page.goto('http://aurora.test/discover')
    await button('重新加载').click()
    await exact(note.title).waitFor()
    await button('登录').click()
    await page.getByPlaceholder('输入手机号').fill('19900000101')
    await page.getByPlaceholder('输入密码').fill('fixture')
    await page.getByRole('checkbox').check()
    await button('登录').click()
    await exact('互动分析').waitFor()
    assert.equal(last('/login').body.type, 2)
    assert.equal(last('/profile').token, 'Bearer fixture-token')
    await page.getByRole('link', { name: '我', exact: true }).click()
    await page.waitForURL('**/user/profile/101')
    await page.locator('.note-card').first().waitFor()
    assert.equal(last('/profile/note/list').body.type, 1)
    await page.getByRole('link', { name: '发现', exact: true }).click()
    await page.waitForURL('**/discover')
    const like = page.locator('.note-card button').first()
    await like.click()
    await exact('测试请求失败').waitFor()
    assert.equal(await like.getAttribute('aria-pressed'), 'false')
    await like.click()
    await page.locator('.note-card button[aria-pressed=true]').waitFor()
    assert.equal((await like.innerText()).trim(), '3')
    await page.locator('.note-card img').first().click()
    await exact('几点看日落？').waitFor()
    await exact('下午五点').waitFor()
    const heart = page.locator('.interactions button').first()
    assert.equal(await heart.getAttribute('aria-pressed'), 'true')
    await heart.click()
    await page.locator('.interactions button[aria-pressed=false]').first().filter({ hasText: '1' }).waitFor()
    assert.equal(last('/comment/unlike').body.commentId, '301')
    await page.mouse.click(14, 200)
    await page.locator('h1.title').waitFor({ state: 'hidden' })
    await page.locator('.note-card img').first().click()
    await exact('几点看日落？').waitFor()
    assert.equal(await heart.getAttribute('aria-pressed'), 'false')
    await heart.click()
    await page.locator('.interactions button[aria-pressed=true]').first().filter({ hasText: '2' }).waitFor()
    assert.equal(last('/comment/like').body.commentId, '301')
    assert.equal(await page.getByRole('button', { name: '删除评论', exact: true }).count(), 1)
    await button('删除评论').click()
    await button('确认删除评论').click()
    await exact('下午五点').waitFor({ state: 'hidden' })
    await exact('几点看日落？').waitFor()
    assert.equal(last('/comment/delete').body.commentId, '302')
    await page.getByPlaceholder('说点什么...').click()
    await page.getByPlaceholder('说点什么...').fill('谢谢分享')
    await button('发送').click()
    await exact('谢谢分享').waitFor()
    assert.equal(last('/comment/publish').body.noteId, note.id)
    await button('编辑笔记').click()
    await page.getByLabel('标题', { exact: true }).fill('日落时分的图书馆')
    await page.getByLabel('正文', { exact: true }).fill('编辑后的正文')
    await button('保存修改').click()
    await page.getByRole('heading', { level: 1, name: '日落时分的图书馆' }).waitFor()
    assert.equal(last('/update').body.id, note.id)
    assert.deepEqual(last('/update').body.imgUris, [note.cover])
    await page.locator('svg[aria-label="笔记点赞"].animate-like').click()
    await page.locator('.note-card').first().locator('button[aria-pressed=false]').waitFor()
    assert.equal((await like.innerText()).trim(), '2')
    await page.locator('svg[aria-label="笔记收藏"].animate-unlike').click()
    await page.locator('svg[aria-label="笔记收藏"].animate-like').waitFor()
    await button('删除笔记').click()
    await button('确认删除').click()
    await page.locator('h1.title').waitFor({ state: 'hidden' })
    assert.equal(last('/delete').body.id, note.id)
    assert.equal(await page.locator('.note-card').count(), 1)
    await page.locator('.note-card img').first().click()
    await page.getByRole('heading', { name: other.title, level: 1 }).waitFor()
    assert.equal(await button('编辑笔记').count(), 0)
    await button('关注').click()
    await button('取消关注').click()
    await button('关注').waitFor()
    assert.equal(last('/relation/follow').body.followUserId, '102')
    assert.equal(last('/relation/unfollow').body.unfollowUserId, '102')
    await page.mouse.click(14, 200)
    await exact('互动分析').click()
    await exact('待核对').waitFor()
    await exact('3 / 2').waitFor()
    if (process.env.AURORA_PREVIEW) {
      await exact('已删除笔记').waitFor({ state: 'hidden' })
      await page.screenshot({ path: process.env.AURORA_PREVIEW })
    }
    await button('刷新数据').click()
    await page.getByText(/未发现差异/).waitFor()
    await button('发布').click()
    await page.locator('input[type=file][accept="image/*"]').first().setInputFiles(path.join(dist, 'campus/201.svg'))
    await page.getByPlaceholder(/填写标题/).fill('图书馆自习记录')
    await page.getByPlaceholder('添加正文').fill('今天在这里学习')
    await exact('选择频道').click()
    await exact('校园生活').last().click()
    const topic = page.getByPlaceholder(/添加话题/)
    await topic.fill('期末')
    await topic.press('Enter')
    await topic.fill('学习')
    await page.locator('span:not([title])').filter({ hasText: /^学习交流$/ }).last().click()
    await topic.fill('自习')
    await topic.press('Enter')
    await button('发布笔记').click()
    await page.waitForURL('**/discover')
    const published = last('/note/publish')
    assert.equal(published.token, 'Bearer fixture-token')
    assert.equal(published.body.channelId, 1)
    assert.deepEqual(published.body.topics, ['期末', 12, '自习'])
    assert.equal(published.body.topicIds, undefined)
    assert.equal(published.body.newTopicNames, undefined)

    // 两个搜索页签都使用服务端的 10 条分页。检查尾页、请求次数与去重。
    for (const total of [0, 10, 11, 21]) {
      await page.goto('http://aurora.test/search?keyword=' + total)
      for (const kind of ['note', 'user']) {
        if (kind === 'user') await exact('用户').first().click()
        const requests = () => calls.filter(c => c.api === '/search/search/' + kind && c.body.keyword === String(total))
        const pages = Math.max(1, Math.ceil(total / 10))
        const cards = page.locator(kind === 'user' ? '.user-card' : '.note-card')
        if (total === 0) {
          await exact('未搜索到相关结果').waitFor()
        } else {
          for (let p = 1; p < pages; p++) {
            await cards.nth(p * 10 - 1).waitFor()
            await button('加载更多').click()
          }
          await page.locator('.bottom-line').waitFor()
        }
        assert.equal(await cards.count(), total)
        assert.deepEqual(requests().map(c => c.body.pageNo), Array.from({ length: pages }, (_, i) => i + 1))
      }
    }
    assert.deepEqual(errors, [])
    console.log('PASS browser fixtures: retry, login, profile, like failure/success, edit, unlike, collect, delete, ownership, comment delete/post, follow/unfollow, analytics, ordered topics, comment liked state, search pagination.')
  } catch (err) {
    console.error('Page errors:', errors, 'Requests:', calls.map(c => c.api).join(' '))
    console.error((await page.locator('body').innerText()).slice(-460))
    throw err
  } finally {
    await browser.close()
  }
}
run().catch(err => { console.error(err); process.exitCode = 1 })
