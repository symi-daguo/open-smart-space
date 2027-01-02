<script lang="ts" setup>
import pageError from '@/assets/svgs/404.svg'
import networkError from '@/assets/svgs/500.svg'
import noPermission from '@/assets/svgs/403.svg'

defineOptions({ name: 'Error' })

interface ErrorMap {
  url: string
  message: string
  buttonText: string
}

const { t } = useI18n()

// 文案随语言切换更新：不刷新页面切换语言后，错误页提示与按钮也使用新语言
const errorMap = computed<Record<string, ErrorMap>>(() => ({
  '404': {
    url: pageError,
    message: t('error.pageError'),
    buttonText: t('error.returnToHome')
  },
  '500': {
    url: networkError,
    message: t('error.networkError'),
    buttonText: t('error.returnToHome')
  },
  '403': {
    url: noPermission,
    message: t('error.noPermission'),
    buttonText: t('error.returnToHome')
  }
}))

// 原生运行时 props 声明，保留取值范围的运行时校验与默认 404
const props = defineProps({
  type: {
    type: String,
    default: '404',
    validator: (v: string) => ['404', '500', '403'].includes(v)
  }
})

const emit = defineEmits(['errorClick'])

const btnClick = () => {
  emit('errorClick', props.type)
}
</script>

<template>
  <main class="error-page flex justify-center" role="alert">
    <div class="text-center">
      <img :src="errorMap[type].url" alt="" width="350" />
      <h1 class="error-page__message">{{ errorMap[type].message }}</h1>
      <div class="error-page__actions">
        <el-button type="primary" @click="btnClick">{{ errorMap[type].buttonText }}</el-button>
      </div>
    </div>
  </main>
</template>

<style lang="scss" scoped>
.error-page {
  padding: var(--space-8, 32px) var(--space-4, 16px);

  &__message {
    margin: 0;
    font-size: var(--text-base, 14px);
    font-weight: var(--font-weight-regular, 400);
    line-height: var(--leading-normal, 1.6);
    color: var(--color-text-secondary, var(--el-color-info));
  }

  &__actions {
    margin-top: var(--space-5, 20px);
  }
}
</style>
