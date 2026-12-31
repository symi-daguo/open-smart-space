/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import { ref } from 'vue'

/** 历史栈最大步数：超出后丢弃最早的一步 */
const MAX_STEPS = 50

/**
 * 设计器撤销 / 重做（50 步）
 *
 * 以整份文档 JSON 快照为粒度：每次单一事务（一次拖动结束、一次按键微移、
 * 一次画完房间、一次加 / 删墙、一次加 / 删开口、一次改名）开始前 push 当前快照，
 * 清空 redo；undo / redo 还原快照后由调用方标脏并触发自动保存。
 *
 * 连续拖动只在手势结束时 commit 一次，因此一个手势只占一步历史。
 */
export function useDesignerHistory() {
  const undoStack: any[] = []
  const redoStack: any[] = []
  const canUndo = ref(false)
  const canRedo = ref(false)

  const sync = () => {
    canUndo.value = undoStack.length > 0
    canRedo.value = redoStack.length > 0
  }

  const clone = (doc: any) => JSON.parse(JSON.stringify(doc))

  /** 事务开始前记录当前快照；push 后清空重做栈 */
  const push = (doc: any) => {
    undoStack.push(clone(doc))
    if (undoStack.length > MAX_STEPS) {
      undoStack.shift()
    }
    redoStack.length = 0
    sync()
  }

  /** 撤销：返回上一份快照；没有可撤销内容时返回 null */
  const undo = (current: any): any | null => {
    const prev = undoStack.pop()
    if (!prev) {
      return null
    }
    redoStack.push(clone(current))
    sync()
    return prev
  }

  /** 重做：返回下一份快照；没有可重做内容时返回 null */
  const redo = (current: any): any | null => {
    const next = redoStack.pop()
    if (!next) {
      return null
    }
    undoStack.push(clone(current))
    sync()
    return next
  }

  /** 清空历史（重新拉取服务端数据 / 加载最新版本 / 恢复草稿后调用） */
  const clear = () => {
    undoStack.length = 0
    redoStack.length = 0
    sync()
  }

  return { push, undo, redo, clear, canUndo, canRedo }
}
