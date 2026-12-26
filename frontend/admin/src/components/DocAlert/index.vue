<template>
  <el-alert v-if="getEnable()" type="success" show-icon>
    <template #title>
      <div @click="goToUrl">{{ '【' + title + '】文档地址：' + url }}</div>
    </template>
  </el-alert>
</template>
<script setup lang="tsx">
import { propTypes } from '@/utils/propTypes'

defineOptions({ name: 'DocAlert' })

const props = defineProps({
  title: propTypes.string,
  url: propTypes.string
})

/** 跳转 URL 链接 */
const goToUrl = () => {
  window.open(props.url)
}

/**
 * 是否开启（默认关闭）
 *
 * 这个提示条渲染的是上游 yudao 的文档链接（形如「【商城手册（功能开启）】文档地址：https://doc.iocoder.cn/mall/build/」），
 * 属于开发期参考，不该出现在交付给客户的界面上。改成默认关闭：
 * 需要临时查看时，构建前设置 VITE_APP_DOCALERT_ENABLE=true 即可，组件本身原样保留。
 */
const getEnable = () => {
  return import.meta.env.VITE_APP_DOCALERT_ENABLE === 'true'
}
</script>
<style scoped>
.el-alert--success.is-light {
  margin-bottom: 10px;
  cursor: pointer;
  border: 1px solid green;
}
</style>
