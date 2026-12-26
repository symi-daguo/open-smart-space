import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// base 必须是 /diagnosis/：nginx 把该 H5 挂在子路径下，静态资源用绝对路径会 404。
// emptyOutDir 显式关掉：Vite 默认会先清空 outDir，本机 rm 被 safe-delete 垫片接管，
// 清空几千个文件会把它们全塞进废纸篓（用户明确要求不许反复擦写硬盘）。
export default defineConfig({
  plugins: [vue()],
  base: '/diagnosis/',
  build: {
    outDir: 'dist',
    emptyOutDir: false,
    target: 'es2020',
    cssCodeSplit: false,
  },
})
