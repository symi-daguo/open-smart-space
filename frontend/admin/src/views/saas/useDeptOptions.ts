/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import { ref } from 'vue'
import { getSimpleDeptList } from '@/api/system/dept'

/**
 * 部门树 + id→名称映射 + 扁平下拉（财务、统计两块共用）
 *
 * 原来是两份实现：财务的 useDeptName 把 ref 写在函数体内，每次调用都是新实例，
 * 等于没有缓存 —— 财务三个页各切一遍就会打 3~4 次 /system/dept/simple-list；
 * 统计的 useStatsDept 才是对的（模块级）。这里合成一份，只保留模块级缓存。
 */
const deptTree = ref<any[]>([])
const deptMap = ref<Record<number, string>>({})
const deptOptions = ref<{ id: number; name: string; level: number }[]>([])

const flatten = (nodes: any[], level = 0) => {
  nodes.forEach((node) => {
    deptMap.value[node.id] = node.name
    deptOptions.value.push({ id: node.id, name: node.name, level })
    if (node.children?.length) {
      flatten(node.children, level + 1)
    }
  })
}

export const useDeptOptions = () => {
  /** 整个 SPA 生命周期只请求一次：已经有树就直接用缓存 */
  const loadDeptTree = async () => {
    if (deptTree.value.length > 0) {
      return
    }
    try {
      deptTree.value = (await getSimpleDeptList()) || []
      deptOptions.value = []
      flatten(deptTree.value)
    } catch {
      // 部门接口不可用不该让整页白屏：下拉为空，后端按「全部分店/部门」返回
    }
  }

  const deptName = (id?: number) => {
    if (id === undefined || id === null) {
      return '—'
    }
    return deptMap.value[id] || `部门 ${id}`
  }

  // 两个板块原来的调用名不同，都留着，避免为了改名去动 9 个页面
  return { deptTree, deptMap, deptOptions, loadDeptTree, loadDeptOptions: loadDeptTree, deptName }
}
