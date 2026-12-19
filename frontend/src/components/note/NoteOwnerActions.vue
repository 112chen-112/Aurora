<template>
  <div class="mb-4 text-sm">
    <div v-if="!mode" class="flex gap-5">
      <button class="font-medium text-gray-600 hover:text-black" @click="edit">编辑笔记</button>
      <button class="text-[#df2946]" @click="mode = 'delete'">删除笔记</button>
    </div>
    <form v-else class="rounded-xl border border-gray-200 p-4" @submit.prevent="submit">
      <template v-if="mode === 'edit'">
        <label class="block font-medium">标题
          <input v-model="title" class="mt-1 mb-3 w-full border-b border-gray-200 py-2" maxlength="64" required>
        </label>
        <label class="block font-medium">正文
          <textarea v-model="content" class="mt-1 w-full rounded-lg bg-gray-50 p-2" rows="5"></textarea>
        </label>
        <p class="text-gray-500">本次编辑保留原图片、视频、频道和话题。</p>
      </template>
      <p v-else>删除后，这篇笔记将从发现页和个人主页移除。确定删除吗？</p>
      <div class="mt-3 flex justify-end gap-4">
        <button type="button" :disabled="busy" @click="mode = ''">取消</button>
        <button type="submit" class="rounded-full bg-[#ff2442] px-4 py-2 text-white disabled:opacity-50"
          :disabled="busy || (mode === 'edit' && !title.trim())">
          {{ busy ? '提交中…' : mode === 'edit' ? '保存修改' : '确认删除' }}
        </button>
      </div>
    </form>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { updateNote, deleteNote } from '@/api/note'
import { message } from '@/utils/message'

const props = defineProps({ note: { type: Object, required: true } })
const emit = defineEmits(['changed'])
const mode = ref('')
const title = ref('')
const content = ref('')
const busy = ref(false)

function edit() {
  title.value = props.note.title
  content.value = props.note.content || ''
  mode.value = 'edit'
}

async function submit() {
  if (busy.value) return
  busy.value = true
  const { id, type, imgUris, videoUri } = props.note
  const deleting = mode.value === 'delete'
  const changes = deleting ? { deleted: true } : { title: title.value.trim(), content: content.value }
  try {
    const result = deleting ? await deleteNote(id) : await updateNote({ id, type, imgUris, videoUri, ...changes })
    if (!result.success) return message.show(result.message || '提交失败')
    mode.value = ''
    emit('changed', { id, ...changes })
    message.show(deleting ? '已删除笔记' : '已保存修改')
  } catch {
    // 请求失败时保留草稿，错误信息由 Axios 统一展示。
  } finally {
    busy.value = false
  }
}
</script>
