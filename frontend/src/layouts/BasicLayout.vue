<template>
  <div class="h-screen max-w-screen-3xl mx-auto">
    <div>
      <!-- 顶部导航栏 -->
      <AppHeader />

      <div class="flex h-[calc(100vh-72px)] px-5 2xl:px-24 pt-[76px]">
        <!-- 左侧侧边栏 -->
        <AppSidebar />

        <!-- 右侧内容区域 -->
        <main class="min-w-0 px-5 grow ml-[320px]">

          
          <router-view :key="userStore.profile.userId || 0"></router-view>
        </main>
      </div>
    </div>
  </div>
</template>

<script setup>
import { useUserStore } from '@/stores/user'
import AppHeader from '@/components/layout/AppHeader.vue'
import AppSidebar from '@/components/layout/AppSidebar.vue'

const userStore = useUserStore()

</script>

<style scoped>
</style> 