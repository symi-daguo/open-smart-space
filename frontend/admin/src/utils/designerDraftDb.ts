/**
 * 设计器本机草稿（原生 IndexedDB，不引入第三方库）
 *
 * 键隔离：`${tenantId}:${userId}:${planId}`，同一浏览器不同登录用户互不串稿；
 * 登出 / 切换用户时由用户会话清理动作调用 deleteAllDrafts() 双保险清除。
 *
 * 值结构：`{ key, planId, revision, savedAt, doc }`，doc 为设计器当前可编辑文档的快照。
 */
import { getCurrentUserId, getTenantId } from '@/utils/auth'

export interface DesignerDraft {
  key: string
  planId: any
  revision: number
  savedAt: string
  doc: any
}

const DB_NAME = 'oss-designer-drafts'
const STORE = 'drafts'
const DB_VERSION = 1

let dbPromise: Promise<IDBDatabase> | null = null

function openDb(): Promise<IDBDatabase> {
  if (dbPromise) {
    return dbPromise
  }
  dbPromise = new Promise((resolve, reject) => {
    const req = indexedDB.open(DB_NAME, DB_VERSION)
    req.onupgradeneeded = () => {
      const db = req.result
      if (!db.objectStoreNames.contains(STORE)) {
        db.createObjectStore(STORE, { keyPath: 'key' })
      }
    }
    req.onsuccess = () => resolve(req.result)
    req.onerror = () => reject(req.error)
  })
  // 打开失败时清空缓存，允许下次调用重试
  dbPromise.catch(() => {
    dbPromise = null
  })
  return dbPromise
}

function draftKey(planId: any): string {
  const tenant = getTenantId() ?? 0
  const user = getCurrentUserId() ?? 0
  return `${tenant}:${user}:${planId}`
}

/** 写入本机草稿（防抖由调用方控制，这里只做单条 put） */
export async function saveDraft(planId: any, revision: number, doc: any): Promise<void> {
  const db = await openDb()
  const value: DesignerDraft = {
    key: draftKey(planId),
    planId,
    revision,
    savedAt: new Date().toISOString(),
    doc
  }
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE, 'readwrite')
    tx.objectStore(STORE).put(value)
    tx.oncomplete = () => resolve()
    tx.onerror = () => reject(tx.error)
  })
}

/** 读取当前方案的本机草稿；没有则返回 null */
export async function getDraft(planId: any): Promise<DesignerDraft | null> {
  const db = await openDb()
  return new Promise((resolve, reject) => {
    const req = db.transaction(STORE).objectStore(STORE).get(draftKey(planId))
    req.onsuccess = () => resolve((req.result as DesignerDraft) || null)
    req.onerror = () => reject(req.error)
  })
}

/** 删除当前方案的本机草稿（保存成功 / 用户选择丢弃后调用） */
export async function deleteDraft(planId: any): Promise<void> {
  const db = await openDb()
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE, 'readwrite')
    tx.objectStore(STORE).delete(draftKey(planId))
    tx.oncomplete = () => resolve()
    tx.onerror = () => reject(tx.error)
  })
}

/** 清空全部本机草稿（登出 / 切换用户时调用，避免下一个登录者读到上一个人的草稿） */
export async function deleteAllDrafts(): Promise<void> {
  const db = await openDb()
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE, 'readwrite')
    tx.objectStore(STORE).clear()
    tx.oncomplete = () => resolve()
    tx.onerror = () => reject(tx.error)
  })
}
