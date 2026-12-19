<template>
  <button v-if="userId && String(userId) !== String(user.profile.userId)" type="button"
    class="w-24 h-10 rounded-full font-bold cursor-pointer disabled:opacity-50"
    :class="active ? 'bg-gray-100 text-gray-700' : 'bg-[#ff2442] text-white'"
    :disabled="busy" :aria-pressed="active" @click.stop="toggle">
    {{ active ? '取消关注' : '关注' }}
  </button>
</template>

<script setup>
import { inject, ref, watch } from 'vue'
import { useUserStore } from '@/stores/user'
import { followUser, unfollowUser } from '@/api/relation'
import { getUserProfile } from '@/api/user'
import { message } from '@/utils/message'

const props = defineProps({
  userId: [String, Number],
  following: { type: [Boolean, Number], default: null }
})
const emit = defineEmits(['changed'])
const user = useUserStore()
const login = inject('showLoginModal')
const active = ref(false)
const busy = ref(false)
watch(() => [props.userId, props.following], () => {
  active.value = Boolean(Number(props.following))
}, { immediate: true })

async function toggle() {
  if (!user.token) {
    login.value = true
    return
  }
  if (busy.value) return
  const id = props.userId
  busy.value = true
  try {
    // 搜索索引可能没有查看者的关注关系。不能把“关注”按钮解释为取消操作。
    if (!active.value && props.following == null) {
      const profile = await getUserProfile(id)
      if (id !== props.userId) return
      if (!profile.success) return message.show(profile.message || '无法读取关注状态')
      if (Number(profile.data.following)) {
        active.value = true
        return message.show('你已关注该用户')
      }
    }
    const next = !active.value
    const result = await (next ? followUser(id) : unfollowUser(id))
    if (id !== props.userId) return
    if (!result.success) return message.show(result.message || '操作失败')
    active.value = next
    emit('changed', next)
    message.show(next ? '关注成功' : '已取消关注')
  } catch {
    // Axios 已提示错误。保持操作前的状态。
  } finally {
    busy.value = false
  }
}
</script>
