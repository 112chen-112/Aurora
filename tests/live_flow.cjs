// Local course database only. Writes one new test note, then logically deletes it.
// The uploaded test cover and the archived note body are retained like any normal deletion.
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { randomUUID } = require('node:crypto')
const { setTimeout: delay } = require('node:timers/promises')
const origin = 'http://127.0.0.1:5173/api'
const label = 'Aurora' + randomUUID().replaceAll('-', '').slice(0, 12)

async function post(route, body, token, expected = true) {
  const headers = token ? { Authorization: 'Bearer ' + token } : {}
  if (!(body instanceof FormData)) {
    headers['Content-Type'] = 'application/json'
    body = JSON.stringify(body)
  }
  const r = await fetch(origin + route, { method: 'POST', headers, body, signal: AbortSignal.timeout(25000) })
  assert.equal(r.status, 200, route + ' HTTP ' + r.status)
  const result = await r.json()
  assert.equal(result.success, expected, route + ' ' + (result.errorCode || '') + ' ' + (result.message || ''))
  return result.data
}

async function until(name, read, timeout = 130000) {
  const deadline = Date.now() + timeout
  while (Date.now() < deadline) {
    const value = await read()
    if (value) return value
    await delay(1200)
  }
  throw Error('Timeout waiting for ' + name)
}

async function main() {
  if (!process.argv.includes('--write-demo')) throw Error('Use --write-demo only with the isolated course demo.')
  const login = id => post('/auth/login', { phone: '19900000' + id, password: 'Aurora2026!', type: 2 })
  const author = await login(101)
  const reader = await login(102)
  assert.equal(String((await post('/user/user/profile', {}, author)).userId), '101')
  assert.equal(String((await post('/user/user/profile', {}, reader)).userId), '102')
  const overview = async () => (await post('/note/analytics/overview', undefined, author)).totals
  const initial = await overview()
  assert.equal(Number(initial.pending), 0, 'Start with consistent demo counters')
  const data = new FormData()
  const file = fs.readFileSync(path.resolve(__dirname, '../frontend/public/campus/202.svg'))
  data.append('file', new Blob([file], { type: 'image/svg+xml' }), '202.svg')
  const cover = await post('/oss/file/upload', data, author)
  assert.equal(new URL(cover).hostname, '127.0.0.1')
  const downloaded = await fetch(cover, { signal: AbortSignal.timeout(15000), redirect: 'error' })
  assert(downloaded.ok && file.equals(Buffer.from(await downloaded.arrayBuffer())), 'Object store returned different bytes')
  const note = { title: label + ' 双话题笔记', content: '正文来自 Cassandra。', imgUris: [cover],
    channelId: 1, type: 0, topics: [11, 12] }
  const id = await post('/note/note/publish', note, author)
  assert.equal(typeof id, 'string')
  assert.match(id, /^\d+$/)
  const detail = () => post('/note/note/detail', { id }, author)
  const search = () => post('/search/search/note', { keyword: label, pageNo: 1 }, author)
  const comments = () => post('/comment/comment/list', { noteId: id, pageNo: 1 }, reader)
  const change = action => post('/note/note/' + action, { id }, reader)
  const interactions = async (diff, replies) => {
    const t = await overview()
    return +t.pending === 0 && +t.notes === +initial.notes + 1 && +t.likes === +initial.likes + diff &&
      +t.collections === +initial.collections + diff && +t.comments === +initial.comments + replies
  }
  try {
    const row = await detail()
    assert.equal(row.content, note.content)
    assert.equal(String(row.id), id)
    assert.equal(String(row.creatorId), '101')
    assert.deepEqual(row.topics.map(t => Number(t.id)), [11, 12])
    await until('new search document', async () => (await search()).some(n => n.noteId === id))
    const edited = { id, type: note.type, imgUris: note.imgUris, title: label + ' 编辑后', content: '更新后的正文。' }
    await post('/note/note/update', edited, reader, false)
    await post('/note/note/update', edited, author)
    assert.equal((await detail()).content, edited.content)
    assert.deepEqual((await detail()).topics.map(t => Number(t.id)), [11, 12])
    await until('indexed title', async () => (await search()).some(n => n.noteId === id && n.title === edited.title))
    console.log('PASS upload, publish, detail, ownership, edit and search propagation', id)
    const main = await post('/comment/comment/publish', { noteId: id, content: '主评论' }, reader)
    await until('main comment', async () => (await comments()).some(c => c.commentId === main))
    const reply = await post('/comment/comment/publish', { noteId: id, content: '首条回复', replyCommentId: main }, author)
    await until('first reply', async () => (await comments()).some(c => c.firstReplyComment?.commentId === reply))
    await post('/comment/comment/delete', { commentId: main }, author, false)
    await until('comment summary', () => interactions(0, 2))
    for (let i = 0; i < 2; i++) {
      await Promise.all([change('like'), change('collect')])
      await until('likes and collections', () => interactions(1, 2))
      await Promise.all([change('unlike'), change('uncollect')])
      await until('both cancellations', () => interactions(0, 2))
    }
    const removed = await post('/comment/comment/delete', { commentId: main }, reader)
    assert.deepEqual(removed.deletedIds.sort(), [main, reply].sort())
    await until('comment deletion', () => interactions(0, 0))
    console.log('PASS comment, reply, delete permissions, two rounds of concurrent interactions and matching totals')
  } finally {
    await post('/note/note/delete', { id }, author)
  }
  await post('/note/note/detail', { id }, author, false)
  await until('search deletion', async () => !(await search()).some(n => n.noteId === id))
  assert.deepEqual(await overview(), initial)
  console.log('PASS logical deletion, search removal, restored public totals')
}
main().catch(error => { console.error(error.message); process.exitCode = 1 })
