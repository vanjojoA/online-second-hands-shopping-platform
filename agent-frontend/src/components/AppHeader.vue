<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Bell, ChatDotRound, Clock, Goods, Plus, Setting, Star, SwitchButton, User as UserIcon } from '@element-plus/icons-vue'
import { userState } from '@/stores/user'
import { clearAuth, updateUser } from '@/utils/auth'
import { getUserInfo, logout } from '@/api/user'
import { getUnreadCount } from '@/api/message'
import { getNotifications } from '@/api/notification'
import { resolveImageUrl } from '@/utils/url'

const router = useRouter()
const route = useRoute()

const unread = ref(0)
const noticeUnread = ref(0)
let timer = null

// 依赖响应式 userState：登录/退出后顶栏会立即切换
const isLoggedIn = computed(() => Boolean(userState.userId))

const avatarUrl = computed(() => resolveImageUrl(userState.avatar))

const avatarText = computed(() => {
  const name = userState.nickname || ''
  return name ? name.slice(0, 1) : '同'
})

const isAdmin = computed(() => Number(userState.role) === 1)

async function refreshChatUnread() {
  try {
    const res = await getUnreadCount()
    unread.value = Number(res.data) || 0
  } catch {
    // 401 时拦截器会统一处理
  }
}

async function refreshNoticeUnread() {
  try {
    const res = await getNotifications()
    const list = Array.isArray(res.data) ? res.data : []
    noticeUnread.value = list.filter((item) => Number(item.isRead) === 0).length
  } catch {
    // 忽略
  }
}

function refreshBadges() {
  if (!isLoggedIn.value) {
    unread.value = 0
    noticeUnread.value = 0
    return
  }
  refreshChatUnread()
  refreshNoticeUnread()
}

async function doLogout() {
  // 先通知后端把当前 Token 加入 Redis 黑名单，再清本地
  try {
    await logout()
  } catch {
    // Token 已失效 / 网络异常也不影响本地退出
  }
  clearAuth()
  ElMessage.success('已退出登录')
  router.replace('/login')
}

function handleCommand(command) {
  if (command === 'logout') {
    doLogout()
  } else if (command === 'my-products') {
    router.push('/my-products')
  } else if (command === 'profile') {
    router.push('/profile')
  } else if (command === 'history') {
    router.push('/history')
  } else if (command === 'favorites') {
    router.push('/favorites')
  } else if (command === 'admin') {
    router.push('/admin')
  }
}

function goLogin() {
  router.push({ name: 'login', query: { redirect: route.fullPath } })
}

function goRegister() {
  router.push({ name: 'register', query: { redirect: route.fullPath } })
}

onMounted(async () => {
  if (!isLoggedIn.value) return

  refreshBadges()
  // 轮询未读数：私信 + 系统通知
  timer = setInterval(refreshBadges, 20000)

  try {
    const res = await getUserInfo()
    const info = res.data || {}
    updateUser({
      userId: info.id,
      nickname: info.nickname || '',
      avatar: info.avatar || '',
      role: info.role
    })
  } catch {
    // 401 已由 axios 拦截器统一处理
  }
})

onBeforeUnmount(() => {
  if (timer) clearInterval(timer)
})

// 路由变化（例如从聊天页返回）时刷新未读
watch(
  () => route.fullPath,
  () => {
    if (isLoggedIn.value) refreshBadges()
  }
)
</script>

<template>
  <header class="app-header">
    <div class="header-inner">
      <router-link to="/products" class="brand" aria-label="校园二手集市首页">
        <span class="brand-mark"><el-icon><Goods /></el-icon></span>
        <span class="brand-name">校园二手集市</span>
      </router-link>

      <div class="header-right">
        <el-button class="publish-btn" type="primary" round :icon="Plus" @click="router.push('/publish')">
          <span class="publish-label">发布商品</span>
        </el-button>

        <el-badge
          v-if="isLoggedIn"
          :value="noticeUnread"
          :max="99"
          :hidden="noticeUnread <= 0"
          class="icon-badge"
        >
          <el-button circle :icon="Bell" class="icon-btn" title="系统通知" aria-label="系统通知" @click="router.push('/notifications')" />
        </el-badge>

        <el-badge
          v-if="isLoggedIn"
          :value="unread"
          :max="99"
          :hidden="unread <= 0"
          class="icon-badge"
        >
          <el-button circle :icon="ChatDotRound" class="icon-btn" title="私信" aria-label="私信" @click="router.push('/messages')" />
        </el-badge>

        <template v-if="isLoggedIn">
          <el-dropdown trigger="click" @command="handleCommand">
            <span class="user-chip">
              <el-avatar :size="30" :src="avatarUrl || undefined" class="user-avatar">{{ avatarText }}</el-avatar>
              <span class="user-name">{{ userState.nickname || '同学' }}</span>
              <el-icon class="arrow"><ArrowDown /></el-icon>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="profile" :icon="UserIcon">个人中心</el-dropdown-item>
                <el-dropdown-item command="my-products" :icon="Goods">我的商品</el-dropdown-item>
                <el-dropdown-item command="favorites" :icon="Star">我的收藏</el-dropdown-item>
                <el-dropdown-item command="history" :icon="Clock">浏览记录</el-dropdown-item>
                <el-dropdown-item v-if="isAdmin" command="admin" :icon="Setting">管理员后台</el-dropdown-item>
                <el-dropdown-item command="logout" :icon="SwitchButton" divided>退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </template>

        <template v-else>
          <el-button round @click="goLogin">登录</el-button>
          <el-button type="primary" round @click="goRegister">注册</el-button>
        </template>
      </div>
    </div>
  </header>
</template>

<style scoped>
.app-header {
  position: sticky;
  top: 0;
  z-index: 20;
  background: rgba(255, 255, 255, .91);
  backdrop-filter: blur(14px);
  border-bottom: 1px solid rgba(224, 232, 225, .9);
}
.header-inner {
  width: min(100%, 1280px);
  height: 68px;
  margin: 0 auto;
  padding: 0 32px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}
.brand { display: flex; align-items: center; gap: 11px; font-weight: 750; font-size: 15px; letter-spacing: .1px; }
.brand-mark { display: grid; place-items: center; width: 36px; height: 36px; color: #fff; border-radius: 12px; background: linear-gradient(145deg, #2d825c, #17573c); box-shadow: 0 5px 12px rgba(30, 103, 69, .18); font-size: 20px; }
.brand-name { color: #24382b; }
.header-right { display: flex; align-items: center; gap: 12px; }
.publish-btn { min-height: 38px; padding-inline: 16px; box-shadow: 0 5px 13px rgba(36, 114, 79, .14); }
.icon-badge { display: inline-flex; }
.icon-btn { color: #526258; border-color: #e6ece7; background: #fff; }
.icon-btn:hover { color: var(--sp-primary); border-color: #bad3c1; background: #f4f8f4; }
.icon-badge :deep(.el-badge__content) { border: 2px solid #fff; }
.user-chip { display: inline-flex; align-items: center; gap: 8px; padding: 4px 10px 4px 4px; border-radius: 999px; cursor: pointer; transition: background .2s ease; outline: none; }
.user-chip:hover { background: #f1f5f1; }
.user-avatar { background: linear-gradient(135deg, #2b8159, #78a774); color: #fff; font-size: 13px; }
.user-name { max-width: 120px; overflow: hidden; color: var(--sp-text); font-size: 13px; text-overflow: ellipsis; white-space: nowrap; }
.arrow { color: var(--sp-muted); font-size: 12px; }
@media (max-width: 760px) {
  .header-inner { height: 62px; padding: 0 18px; }
  .header-right { gap: 8px; }
  .brand-name, .user-name { display: none; }
  .brand-mark { width: 34px; height: 34px; }
}
@media (max-width: 420px) {
  .header-inner { padding-inline: 12px; gap: 8px; }
  .header-right { gap: 5px; }
  .publish-btn { width: 38px; height: 38px; padding: 0; }
  .publish-btn :deep(.el-icon) { margin: 0; }
  .publish-label { display: none; }
  .header-right > :deep(.el-button:not(.publish-btn)) { padding-inline: 10px; }
}
</style>
