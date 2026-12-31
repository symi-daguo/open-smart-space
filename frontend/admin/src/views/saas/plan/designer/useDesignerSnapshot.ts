/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

import { onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import {
  getDesignerData,
  saveDesignerSnapshot,
  type PlanSnapshotPayload,
  type PlanSnapshotResp
} from '@/api/saas/plan/designer'
import { newRequestId } from '@/utils/requestId'
import { deleteDraft, getDraft, saveDraft } from '@/utils/designerDraftDb'
import type { DesignerState } from './useDesigner'
import type { useDesignerHistory } from './useDesignerHistory'

export type SaveStatus = 'saved' | 'saving' | 'dirty' | 'conflict' | 'error' | 'offline'

const SAVE_DEBOUNCE_MS = 650
const DRAFT_DEBOUNCE_MS = 300
const RETRY_BASE_MS = 3000
const RETRY_MAX_MS = 10000

/**
 * 设计器快照保存与本机草稿
 *
 * 数据流：本地编辑 → 标脏（dirty）→ 300ms 防抖写 IndexedDB 草稿 → 650ms 防抖调用
 * PUT /saas/plan/designer/snapshot（带 X-Request-Id 与 expectedRevision）。
 *
 * 并发：保存中再来变更只排队，完成后再存一次，不丢最新状态；失败按指数退避重试
 * （同内容复用同一个 requestId），离线时标记 offline，恢复在线立即重试；
 * 409 版本冲突停止自动保存，弹冲突弹窗由用户选择处理方式。
 */
export function useDesignerSnapshot(
  d: DesignerState,
  history: ReturnType<typeof useDesignerHistory>
) {
  const revision = ref<number>(0)
  const status = ref<SaveStatus>('saved')
  const lastSavedAt = ref<Date | null>(null)

  const conflictVisible = ref(false)
  const conflictMessage = ref('')
  const conflictRevision = ref<number | null>(null)

  const draftVisible = ref(false)
  const draftSavedAt = ref('')
  const pendingDraftDoc = ref<any>(null)

  const pendingDeleted = reactive({
    roomIds: [] as any[],
    wallIds: [] as any[],
    openingIds: [] as any[]
  })

  let requestId: string | null = null
  let saving = false
  let queued = false
  let saveTimer: number | null = null
  let draftTimer: number | null = null
  let retryTimer: number | null = null
  let retryAttempt = 0

  const clearTimer = (t: number | null) => (t ? window.clearTimeout(t) : null)

  /** 从服务端数据同步版本号（load 成功后调用） */
  const syncRevision = () => {
    revision.value = Number(d.data.value?.revision) || 0
  }

  // ==================== 标脏 / 调度 ====================

  const markDirty = () => {
    if (status.value === 'conflict') {
      return
    }
    d.dirty.value = true
    if (status.value !== 'saving') {
      status.value = 'dirty'
    }
    scheduleDraft()
    scheduleSave()
  }

  const scheduleSave = () => {
    clearTimer(saveTimer)
    saveTimer = window.setTimeout(() => {
      void doSave()
    }, SAVE_DEBOUNCE_MS)
  }

  const scheduleDraft = () => {
    clearTimer(draftTimer)
    draftTimer = window.setTimeout(() => {
      if (!d.data.value) {
        return
      }
      void saveDraft(
        d.planId.value,
        revision.value,
        JSON.parse(JSON.stringify(d.data.value))
      ).catch(() => {})
    }, DRAFT_DEBOUNCE_MS)
  }

  // ==================== 快照保存 ====================

  const buildPayload = (): PlanSnapshotPayload => {
    const data = d.data.value!
    const floorplans = (data.floorplans || []).map((f) => ({
      id: f.id,
      name: f.name,
      scaleRatio: f.scaleRatio,
      imageWidth: f.imageWidth,
      imageHeight: f.imageHeight,
      floorIndex: f.floorIndex,
      sort: f.sort,
      ceilingHeight: f.ceilingHeight,
      cropX: f.cropX ?? null,
      cropY: f.cropY ?? null,
      cropW: f.cropW ?? null,
      cropH: f.cropH ?? null
    }))
    const rooms = (data.floorplans || []).flatMap((f) => f.rooms || []).map((r) => ({
      id: r.id ?? undefined,
      clientId: r.clientId,
      floorplanId: r.floorplanId,
      name: r.name,
      shapeType: r.shapeType ?? 1,
      rectX: r.rectX,
      rectY: r.rectY,
      rectW: r.rectW,
      rectH: r.rectH,
      polygon: r.polygon || undefined,
      areaSqm: r.areaSqm ?? null,
      // 空串 = 清空房间类型；null（老客户端不传）由后端保留原值
      roomType: r.roomType ?? ''
    }))
    const walls = (data.walls || []).map((w) => ({
      id: w.id ?? undefined,
      clientId: w.clientId,
      floorplanId: w.floorplanId,
      x1: w.x1,
      y1: w.y1,
      x2: w.x2,
      y2: w.y2,
      wallType: w.wallType ?? 1,
      material: w.material ?? 'drywall',
      thicknessPx: w.thicknessPx ?? 6,
      realThicknessM: w.realThicknessM ?? null,
      color: w.color ?? '',
      opacity: w.opacity ?? 1,
      heightM: w.heightM ?? 1.3
    }))
    const openings = (data.walls || []).flatMap((w) =>
      (w.openings || []).map((o) => ({
        id: o.id ?? undefined,
        clientId: o.clientId,
        wallId: w.id ?? undefined,
        wallClientId: w.clientId,
        openingType: o.openingType ?? 1,
        offsetRatio: o.offsetRatio ?? 0.5,
        widthPx: o.widthPx ?? 40,
        material: o.material ?? null,
        deviceId: o.deviceId ?? null,
        manualState: o.manualState ?? 0,
        heightM: o.heightM ?? null
      }))
    )
    const items = (data.floorplans || [])
      .flatMap((f) => f.items || [])
      .map((it) => ({
        id: it.id,
        posX: it.posX,
        posY: it.posY,
        rotation: Number(it.rotation) || 0,
        iconKey: it.iconKey ?? null,
        pointSize: it.pointSize ?? null,
        // 空对象 = 清空点位参数覆盖；null（老客户端不传）由后端保留原值
        params: it.params ?? {}
      }))
    return {
      planId: d.planId.value,
      expectedRevision: revision.value,
      floorplans,
      rooms,
      walls,
      openings,
      items,
      analysis: data.analysis ?? {},
      deleted: {
        roomIds: [...pendingDeleted.roomIds],
        wallIds: [...pendingDeleted.wallIds],
        openingIds: [...pendingDeleted.openingIds]
      }
    }
  }

  const applyIdMap = (idMap: Record<string, any>) => {
    const data = d.data.value
    if (!data) {
      return
    }
    const walls = data.walls || []
    for (const w of walls) {
      if (!w.id && w.clientId && idMap[w.clientId] != null) {
        w.id = idMap[w.clientId]
      }
    }
    for (const f of data.floorplans || []) {
      for (const r of f.rooms || []) {
        if (!r.id && r.clientId && idMap[r.clientId] != null) {
          r.id = idMap[r.clientId]
        }
      }
    }
    for (const w of walls) {
      for (const o of w.openings || []) {
        if (!o.id && o.clientId && idMap[o.clientId] != null) {
          o.id = idMap[o.clientId]
        }
      }
    }
  }

  const onSaveSuccess = (resp: PlanSnapshotResp) => {
    revision.value = Number(resp.revision) || 0
    applyIdMap(resp.idMap || {})
    pendingDeleted.roomIds = []
    pendingDeleted.wallIds = []
    pendingDeleted.openingIds = []
    // 内容已落库：下一次变更换一个新的幂等编号
    requestId = null
    retryAttempt = 0
    d.dirty.value = false
    status.value = 'saved'
    lastSavedAt.value = new Date()
    void deleteDraft(d.planId.value).catch(() => {})
  }

  const onSaveError = (err: any) => {
    if (err?.code === 409) {
      status.value = 'conflict'
      conflictMessage.value = err?.message || '方案已在其他窗口被修改'
      const m = /当前版本\s*(\d+)/.exec(err?.message || '')
      conflictRevision.value = m ? Number(m[1]) : err?.data?.revision ?? null
      conflictVisible.value = true
      return
    }
    d.dirty.value = true
    status.value = navigator.onLine === false ? 'offline' : 'error'
    scheduleRetry()
  }

  const scheduleRetry = () => {
    clearTimer(retryTimer)
    const delay = Math.min(RETRY_MAX_MS, RETRY_BASE_MS * 2 ** retryAttempt)
    retryAttempt += 1
    retryTimer = window.setTimeout(() => {
      void doSave()
    }, delay)
  }

  const doSave = async () => {
    if (!d.data.value) {
      return
    }
    if (saving) {
      queued = true
      return
    }
    saving = true
    status.value = 'saving'
    try {
      const payload = buildPayload()
      if (!requestId) {
        requestId = newRequestId()
      }
      const resp = await saveDesignerSnapshot(payload, requestId)
      onSaveSuccess(resp)
    } catch (err: any) {
      onSaveError(err)
    } finally {
      saving = false
      if (queued) {
        queued = false
        void doSave()
      }
    }
  }

  /** 工具栏「保存」按钮：立即触发一次快照保存（不等防抖） */
  const saveNow = async () => {
    clearTimer(saveTimer)
    await doSave()
  }

  // ==================== 冲突弹窗处理 ====================

  /** 加载最新版本：丢弃本地修改，重拉服务端数据，清空历史与本机草稿 */
  const resolveConflictLoadLatest = async () => {
    conflictVisible.value = false
    history.clear()
    await deleteDraft(d.planId.value).catch(() => {})
    await d.load(true)
    // 重拉后必须把新版本号同步到本地，否则下一次保存仍携带旧 expectedRevision 再次 409
    syncRevision()
    status.value = 'saved'
    d.dirty.value = false
  }

  /** 保留本地修改并覆盖：取最新版本号后以本地 doc 再存一次 */
  const resolveConflictOverride = async () => {
    conflictVisible.value = false
    try {
      const latest = await getDesignerData(d.planId.value)
      revision.value = Number(latest?.revision) || 0
      await doSave()
    } catch (err: any) {
      status.value = 'conflict'
      conflictMessage.value = err?.message || '方案已在其他窗口被修改'
      conflictVisible.value = true
    }
  }

  /** 暂不处理：关闭弹窗，本地修改与草稿保留，状态维持 conflict */
  const resolveConflictDismiss = () => {
    conflictVisible.value = false
  }

  // ==================== 本机草稿 ====================

  /** load 成功后检查本机草稿：版本相同且内容不同 → 弹恢复 / 丢弃 */
  const checkDraftAfterLoad = async () => {
    if (!d.data.value) {
      return
    }
    try {
      const draft = await getDraft(d.planId.value)
      if (!draft) {
        return
      }
      if (Number(draft.revision) !== revision.value) {
        await deleteDraft(d.planId.value).catch(() => {})
        return
      }
      const same = JSON.stringify(draft.doc) === JSON.stringify(d.data.value)
      if (same) {
        await deleteDraft(d.planId.value).catch(() => {})
        return
      }
      pendingDraftDoc.value = draft.doc
      draftSavedAt.value = draft.savedAt
      draftVisible.value = true
    } catch {
      // 草稿读取失败不阻塞主流程
    }
  }

  const restoreDraft = () => {
    if (!pendingDraftDoc.value) {
      return
    }
    d.data.value = pendingDraftDoc.value
    history.clear()
    d.clearSelect()
    markDirty()
    draftVisible.value = false
  }

  const discardDraft = async () => {
    await deleteDraft(d.planId.value).catch(() => {})
    draftVisible.value = false
  }

  /** 离页前把当前内容落一份草稿（路由离开确认 / 关闭页面前调用） */
  const flushDraft = async () => {
    if (!d.data.value || !d.dirty.value) {
      return
    }
    await saveDraft(d.planId.value, revision.value, JSON.parse(JSON.stringify(d.data.value))).catch(() => {})
  }

  // ==================== 在线 / 离线 ====================

  const onOnline = () => {
    if (status.value === 'offline' || status.value === 'error') {
      void doSave()
    }
  }
  const onOffline = () => {
    if (status.value !== 'conflict') {
      status.value = 'offline'
    }
  }

  onMounted(() => {
    window.addEventListener('online', onOnline)
    window.addEventListener('offline', onOffline)
  })
  onBeforeUnmount(() => {
    window.removeEventListener('online', onOnline)
    window.removeEventListener('offline', onOffline)
    clearTimer(saveTimer)
    clearTimer(draftTimer)
    clearTimer(retryTimer)
  })

  return {
    revision,
    status,
    lastSavedAt,
    conflictVisible,
    conflictMessage,
    conflictRevision,
    draftVisible,
    draftSavedAt,
    pendingDeleted,
    syncRevision,
    markDirty,
    saveNow,
    resolveConflictLoadLatest,
    resolveConflictOverride,
    resolveConflictDismiss,
    checkDraftAfterLoad,
    restoreDraft,
    discardDraft,
    flushDraft
  }
}
