/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */
import type { PALETTE } from '@/styles/palette'

declare module '@vue/runtime-core' {
  interface ComponentCustomProperties {
    $palette: typeof PALETTE
  }
}

export {}
