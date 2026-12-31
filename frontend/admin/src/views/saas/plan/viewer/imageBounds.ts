/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 从平面图里找出「真正有内容」的范围，切掉四周的空白
 *
 * <h3>为什么不能只靠房间数据</h3>
 * 户型数据里只有房间矩形，实测这张图：房间框 (306,64)-(1223,910)，
 * 但图片是 1536×1024 —— 阳台、外廊、设备平台这些没有登记成房间的区域全在框外。
 * 拿房间框去裁，客户会说「平面图显示不完整」。
 *
 * <h3>为什么不是「按图片尺寸裁」</h3>
 * 上传的平面图四周自带一圈纯色留白（实测 #b6b7b7），那圈灰是**图片内容**。
 * 不管画布怎么调色，它都会显示成一块「灰底方纸」。
 *
 * <h3>做法</h3>
 * 把图缩到一个很小的离屏画布上（240px 宽），逐像素扫，
 * 找出「非背景色」的包围盒，再按比例映射回原图坐标。
 *
 * <p>缩采样而不是全尺寸扫：1536×1024 是 157 万像素，纯 JS 扫要几十毫秒且会卡主线程；
 * 缩到 240 宽只有 1 万像素，一帧内跑完，精度对裁剪来说完全够（1px 误差 × 6.4 倍 = 6px）。
 *
 * <p>纯前端计算，不经服务器 —— 客户多开几次页面也不会给后端加负担。
 */

/** 检测结果：原图坐标系下的内容包围盒 */
export interface ContentBounds {
  x: number
  y: number
  w: number
  h: number
  /** 判定用的背景色，调试时看 */
  bg: string
}

/**
 * 缩采样宽度
 *
 * <p>240 是折中：再小会把细墙线抹掉（墙约 6-8px，缩 6.4 倍后剩 1px，刚好能识别）；
 * 再大就开始吃性能。
 */
const SAMPLE_WIDTH = 240

/**
 * 判断一个像素算不算「建筑内容」
 *
 * <p><b>为什么不用「和背景色的差值」</b>：效果图的地面背景是**中性灰**（实测 #c9cbd1），
 * 而它旁边就是米色地板 —— 两者差值很小，按差值判会把背景一起算成内容，
 * 结果裁了个寂寞（图上还是留一圈灰）。
 *
 * <p>换成两个正交特征，建筑和背景就分得很干净：
 * <ul>
 *   <li><b>饱和度</b>（max−min）：背景是中性灰，饱和度 ≈ 5~8；
 *       地板米黄 / 木色饱和度 40~80，一眼分开</li>
 *   <li><b>亮度</b>：墙体是近黑色，亮度 < 90，不管有没有颜色都算内容</li>
 * </ul>
 *
 * <p>纯白地板 / 纯灰地板这种极端情况会漏判，但会退回房间包围盒兜底，不会切坏。
 */
const isContent = (r: number, g: number, b: number): boolean => {
  const max = Math.max(r, g, b)
  const min = Math.min(r, g, b)
  const saturation = max - min
  const luminance = 0.299 * r + 0.587 * g + 0.114 * b
  return saturation > 14 || luminance < 96
}

/**
 * 检测图片内容范围
 *
 * @param url 图片地址（同源或允许 CORS）
 * @returns 检测失败（跨域 / 加载失败 / 全同色）时返回 null，调用方退回房间包围盒
 */
export const detectContentBounds = (url: string): Promise<ContentBounds | null> => {
  return new Promise((resolve) => {
    if (!url) {
      resolve(null)
      return
    }
    const img = new Image()
    img.crossOrigin = 'anonymous'

    img.onload = () => {
      try {
        const sw = SAMPLE_WIDTH
        const sh = Math.max(1, Math.round((img.height / img.width) * sw))
        const canvas = document.createElement('canvas')
        canvas.width = sw
        canvas.height = sh
        const ctx = canvas.getContext('2d', { willReadFrequently: true })
        if (!ctx) {
          resolve(null)
          return
        }
        ctx.drawImage(img, 0, 0, sw, sh)
        const { data } = ctx.getImageData(0, 0, sw, sh)

        /*
         * 背景色取四角的平均。
         *
         * 不用「左上角单点」：有些图左上角恰好压着一块家具或阴影，
         * 拿它当背景色会导致整张图都被判定为「内容」，裁了个寂寞。
         */
        const corners = [
          [0, 0],
          [sw - 1, 0],
          [0, sh - 1],
          [sw - 1, sh - 1]
        ]
        let br = 0
        let bg = 0
        let bb = 0
        for (const [cx, cy] of corners) {
          const i = (cy * sw + cx) * 4
          br += data[i]
          bg += data[i + 1]
          bb += data[i + 2]
        }
        const bgColor: [number, number, number] = [
          Math.round(br / corners.length),
          Math.round(bg / corners.length),
          Math.round(bb / corners.length)
        ]

        // 逐行逐列找第一个/最后一个「非背景」像素
        let minX = sw
        let minY = sh
        let maxX = -1
        let maxY = -1
        for (let y = 0; y < sh; y++) {
          for (let x = 0; x < sw; x++) {
            const i = (y * sw + x) * 4
            if (data[i + 3] < 8) {
              continue // 透明像素当背景
            }
            if (!isContent(data[i], data[i + 1], data[i + 2])) {
              continue
            }
            if (x < minX) minX = x
            if (x > maxX) maxX = x
            if (y < minY) minY = y
            if (y > maxY) maxY = y
          }
        }

        // 什么都没检出来（纯色图）：交给调用方回退
        if (maxX < 0 || maxY < 0 || maxX <= minX || maxY <= minY) {
          resolve(null)
          return
        }

        // 映射回原图坐标
        const kx = img.width / sw
        const ky = img.height / sh
        resolve({
          x: minX * kx,
          y: minY * ky,
          w: (maxX - minX + 1) * kx,
          h: (maxY - minY + 1) * ky,
          bg: `rgb(${bgColor[0]},${bgColor[1]},${bgColor[2]})`
        })
      } catch {
        // 跨域污染画布（getImageData 抛错）：退回房间包围盒
        resolve(null)
      }
    }

    img.onerror = () => resolve(null)
    img.src = url
  })
}

/**
 * 把内容包围盒按比例外扩一圈，作为最终裁剪范围
 *
 * <p>为什么要外扩：检测到的是「最后一个非背景像素」，而墙体有描边、
 * 家具阴影可能比墙淡 —— 紧贴着切会切掉半条墙。留 2% 保证视觉完整。
 */
export const padBounds = (b: ContentBounds, ratio = 0.012): ContentBounds => {
  const pad = Math.max(b.w, b.h) * ratio
  return {
    x: b.x - pad,
    y: b.y - pad,
    w: b.w + pad * 2,
    h: b.h + pad * 2,
    bg: b.bg
  }
}
