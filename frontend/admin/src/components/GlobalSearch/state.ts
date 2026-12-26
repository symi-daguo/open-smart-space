import { ref } from 'vue'

/**
 * 全局命令面板可见态（模块级单例）：
 * App 挂载面板，顶栏入口与全局快捷键都通过这里打开，避免同时存在多个弹层。
 */
const visible = ref(false)

export const openGlobalSearch = () => {
  visible.value = true
}

export const closeGlobalSearch = () => {
  visible.value = false
}

export const useGlobalSearchVisible = () => visible
