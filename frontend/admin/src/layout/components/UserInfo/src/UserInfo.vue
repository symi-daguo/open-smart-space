<script lang="ts" setup>
import { useBrandLogo } from '@/utils/brandLogo'

const brandLogo = useBrandLogo('onDark')
import { ElMessageBox } from 'element-plus'

import { useDesign } from '@/hooks/web/useDesign'
import { useTagsViewStore } from '@/store/modules/tagsView'
import { useUserStore } from '@/store/modules/user'
import LockDialog from './components/LockDialog.vue'
import LockPage from './components/LockPage.vue'
import { useLockStore } from '@/store/modules/lock'

defineOptions({ name: 'UserInfo' })

const { t } = useI18n()

const { push, replace } = useRouter()

const userStore = useUserStore()

const tagsViewStore = useTagsViewStore()

const { getPrefixCls } = useDesign()

const prefixCls = getPrefixCls('user-info')

const avatar = computed(() => userStore.user.avatar || brandLogo.value)
const userName = computed(() => userStore.user.nickname ?? 'Admin')

// 锁定屏幕
const lockStore = useLockStore()
const getIsLock = computed(() => lockStore.getLockInfo?.isLock ?? false)
const dialogVisible = ref<boolean>(false)
const lockScreen = () => {
  dialogVisible.value = true
}

const loginOut = async () => {
  try {
    await ElMessageBox.confirm(t('common.loginOutMessage'), t('common.reminder'), {
      confirmButtonText: t('common.ok'),
      cancelButtonText: t('common.cancel'),
      type: 'warning'
    })
    await userStore.loginOut()
    tagsViewStore.delAllViews()
    replace('/login?redirect=/index')
  } catch {}
}
const toProfile = async () => {
  push('/user/profile')
}
// 上游「开发文档」跳转已停用（交付界面不出现原作者文档站）。
// 需要恢复时取消下面注释，并同时取消模板里 ElDropdownItem 的注释。
// const toDocument = () => {
//   window.open('https://doc.iocoder.cn/')
// }
</script>

<template>
  <ElDropdown class="header-action" :class="prefixCls" trigger="click">
    <div
      class="flex items-center"
      :aria-label="`${t('layout.accountMenu')}：${userName}`"
      aria-haspopup="menu"
    >
      <!-- 无用户头像时用品牌 logo：直接绑 brandLogo，后台换图立即同步（ElAvatar 内部会缓存 src） -->
      <img
        v-if="!userStore.user.avatar"
        :src="brandLogo"
        alt=""
        class="brand-avatar__img !h-30px !w-30px rounded-[50%]"
      />
      <ElAvatar v-else :src="userStore.user.avatar" alt="" class="!h-30px !w-30px rounded-[50%]" />
      <span class="text-14px text-[var(--top-header-text-color)] <lg:hidden">
        {{ userName }}
      </span>
    </div>
    <template #dropdown>
      <ElDropdownMenu>
        <ElDropdownItem>
          <Icon icon="ep:tools" />
          <div @click="toProfile">{{ t('common.profile') }}</div>
        </ElDropdownItem>
        <!--
          上游「开发文档」入口（跳 https://doc.iocoder.cn/）已隐藏：
          交付界面不该出现原作者文档站。toDocument 函数保留，需要时取消注释即可。
        <ElDropdownItem>
          <Icon icon="ep:menu" />
          <div @click="toDocument">{{ t('common.document') }}</div>
        </ElDropdownItem>
        -->
        <ElDropdownItem divided>
          <Icon icon="ep:lock" />
          <div @click="lockScreen">{{ t('lock.lockScreen') }}</div>
        </ElDropdownItem>
        <ElDropdownItem divided @click="loginOut">
          <Icon icon="ep:switch-button" />
          <div>{{ t('common.loginOut') }}</div>
        </ElDropdownItem>
      </ElDropdownMenu>
    </template>
  </ElDropdown>

  <LockDialog v-if="dialogVisible" v-model="dialogVisible" />

  <teleport to="body">
    <transition name="fade-bottom" mode="out-in">
      <LockPage v-if="getIsLock" />
    </transition>
  </teleport>
</template>

<style scoped lang="scss">
.fade-bottom-enter-active,
.fade-bottom-leave-active {
  transition:
    opacity 0.25s,
    transform 0.3s;
}

.fade-bottom-enter-from {
  opacity: 0;
  transform: translateY(-10%);
}

.fade-bottom-leave-to {
  opacity: 0;
  transform: translateY(10%);
}
</style>
