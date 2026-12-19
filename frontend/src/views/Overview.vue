<template>
  <section class="overview" :aria-busy="loading">
    <header>
      <div>
        <h1>互动分析</h1>
        <p>仅统计公开且有效的笔记，已取消的点赞和收藏不计入。</p>
      </div>
      <button v-if="user.token" :disabled="loading" @click="refresh">
        {{ loading ? '刷新中…' : '刷新数据' }}
      </button>
    </header>
    <div v-if="!user.token" class="notice">
      登录后可查看互动数据。
      <button @click="showLogin">登录</button>
    </div>
    <p v-else-if="error" role="alert" class="notice">{{ error }}</p>
    <template v-else-if="data">
      <dl>
        <div v-for="(label, key) in labels" :key="key">
          <dt>{{ label }}</dt>
          <dd>{{ format(data.totals[key]) }}</dd>
        </div>
      </dl>
      <div class="charts">
        <article>
          <h2>话题笔记数</h2>
          <p>一篇笔记可计入多个话题，最多列出 10 个。</p>
          <div v-for="topic in data.topics" :key="topic.name" class="bar">
            <span :title="topic.name">{{ topic.name }}</span>
            <div><i :style="{ width: (100 * topic.total / maxTotal) + '%' }"></i></div>
            <b>{{ format(topic.total) }}</b>
          </div>
          <p v-if="!data.topics.length">暂无话题</p>
        </article>
        <article>
          <h2>笔记点赞排行</h2>
          <p>按有效点赞数排序，最多列出 10 篇。</p>
          <div class="table-wrap">
            <table>
              <thead><tr><th>笔记 / 作者</th><th>点赞</th><th>收藏</th><th>评论</th></tr></thead>
              <tbody>
                <tr v-for="row in data.ranking" :key="row.note_id">
                  <td>{{ row.title }}<small>{{ row.author }}</small></td>
                  <td v-for="field in metrics" :key="field">{{ format(row[field]) }}</td>
                </tr>
              </tbody>
            </table>
          </div>
          <p v-if="!data.ranking.length">暂无公开笔记</p>
        </article>
      </div>
      <article class="check">
        <h2>互动明细与汇总表核对</h2>
        <p v-if="!Number(data.totals.pending)" class="ok" role="status">
          已核对 {{ format(data.totals.notes) }} 篇笔记，未发现差异。
        </p>
        <template v-else>
          <p class="warn" role="status">{{ format(data.totals.pending) }} 篇待核对。异步计数可能有延迟，请稍后刷新。</p>
          <p>以下按“明细 / 汇总”展示前 20 篇，横线表示缺少汇总值。</p>
          <div class="table-wrap">
            <table>
              <thead><tr><th>笔记</th><th>点赞</th><th>收藏</th><th>评论</th><th>核对结果</th></tr></thead>
              <tbody>
                <tr v-for="row in data.pending" :key="row.note_id">
                  <td>{{ row.title }}</td>
                  <td v-for="field in metrics" :key="field"
                    :class="{ warn: row['saved_' + field] == null || Number(row[field]) !== Number(row['saved_' + field]) }">
                    {{ format(row[field]) }} / {{ format(row['saved_' + field]) }}
                  </td>
                  <td>{{ row.result }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </template>
      </article>
    </template>
    <p v-else role="status">正在读取互动数据…</p>
  </section>
</template>

<script setup>
import { computed, inject, onMounted, ref } from 'vue'
import { useUserStore } from '@/stores/user'
import { getOverview } from '@/api/note'

const user = useUserStore()
const login = inject('showLoginModal')
function showLogin() { login.value = true }
const labels = { notes: '公开笔记', likes: '有效点赞', collections: '有效收藏', comments: '评论与回复' }
const metrics = ['likes', 'collections', 'comments']
const loading = ref(false)
const error = ref('')
const data = ref(null)
const maxTotal = computed(() => Math.max(1, ...data.value.topics.map(t => Number(t.total))))
const format = value => value == null ? '—' : Number(value).toLocaleString('zh-CN')

async function refresh() {
  if (loading.value || !user.token) return
  loading.value = true
  error.value = ''
  try {
    const res = await getOverview()
    if (!res.success || !res.data) error.value = res.message || '互动数据加载失败'
    else data.value = res.data
  } catch {
    error.value = '暂时无法连接到笔记服务，请稍后刷新。'
  } finally {
    loading.value = false
  }
}

onMounted(refresh)
</script>

<style scoped>
.overview { max-width: 1150px; margin: 0 auto; padding: 20px 0 60px; color: #222630; font-size: 14px; }
header { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
h1 { font-size: 27px; font-weight: 750; }
h2 { font-size: 17px; font-weight: 650; }
p, dt, small { color: #6a717d; }
p { margin: 6px 0 16px; line-height: 1.7; font-size: 13px; }
button { padding: 9px 20px; background: #282b35; color: white; border-radius: 24px; cursor: pointer; white-space: nowrap; }
button:disabled { opacity: .6; }
dl, .charts { display: grid; gap: 16px; margin: 14px 0 18px; }
dl { grid-template-columns: repeat(4, 1fr); }
dl div { background: #f5f6f8; border-radius: 16px; padding: 18px 22px; }
dl div:first-child { background: #fff0f2; color: #d32646; }
dd { font-size: 30px; font-weight: 700; margin-top: 5px; }
.charts { grid-template-columns: minmax(260px, 2fr) minmax(330px, 3fr); }
article, .notice { min-width: 0; padding: 22px; border: 1px solid #e8e9ec; border-radius: 18px; }
.bar { display: grid; align-items: center; gap: 10px; grid-template-columns: 6em 1fr auto; margin: 22px 0; }
.bar span { white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.bar div, i { height: 9px; border-radius: 5px; background: #f3f3f5; }
i { display: block; background: #ff4762; }
.table-wrap { overflow-x: auto; }
table { width: 100%; font-variant-numeric: tabular-nums; }
th, td { padding: 10px 6px; text-align: right; white-space: nowrap; }
th { color: #686f7a; font-weight: 500; background: #f7f8fa; }
th:first-child, td:first-child { text-align: left; white-space: normal; word-break: break-all; }
td { border-bottom: 1px solid #eee; }
small { display: block; }
.check p:last-child { margin-bottom: 0; }
.ok { color: #137451; }
.warn { color: #b44510; font-weight: 600; }
@media (max-width: 1080px) { .charts { grid-template-columns: 1fr; } dl { grid-template-columns: repeat(2, 1fr); } }
</style>
