/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

/**
 * 内置办公演示场景（两层：1F 约 525㎡ / 2F 约 360㎡）
 *
 * 纯前端本地数据，不访问后端；与真实方案使用同一套 TwinManifest / TwinScene 管线。
 * 点位默认 deviceVisual.source = 'local'，控制请求在本地预演（applyLocalControl），
 * 因此「不对接 HA 也能完整演示」；切换到真实方案后自动改用方案数据与真实实体。
 *
 * 所有坐标单位为像素（1m = 100px，scaleRatio = 100），与方案设计器一致。
 */

export interface OfficeDemoFloor {
  id: number
  name: string
  floorIndex: number
  floorplan: Record<string, any>
  rooms: any[]
  walls: any[]
  items: any[]
}

export interface OfficeDemoPlan {
  id: string
  planName: string
  floors: OfficeDemoFloor[]
}

const rectRoom = (id: string, name: string, x: number, y: number, w: number, h: number) => ({
  id,
  name,
  shapeType: 1,
  rectX: x,
  rectY: y,
  rectW: w,
  rectH: h
})

let wallSeq = 0
const wall = (
  x1: number,
  y1: number,
  x2: number,
  y2: number,
  openings: any[] = [],
  realThicknessM = 0.14
) => {
  wallSeq += 1
  return {
    id: `demo-w-${wallSeq}`,
    x1,
    y1,
    x2,
    y2,
    realThicknessM,
    thicknessPx: Math.round(realThicknessM * 100),
    openings
  }
}
const door = (ratio: number, widthPx = 90, heightM = 2.2) => ({
  openingType: 1,
  offsetRatio: ratio,
  widthPx,
  heightM
})
const win = (ratio: number, widthPx = 260, heightM = 1.6) => ({
  openingType: 2,
  offsetRatio: ratio,
  widthPx,
  heightM
})

// ---------- 视觉状态工厂（本地模拟） ----------
const light = (on: boolean, brightnessPct = 85, colorTempK = 4200, rgbHex?: string) => ({
  domain: 'light',
  source: 'local',
  available: true,
  on,
  brightnessPct,
  colorTempK,
  rgbHex,
  stateText: on ? `已开启 · ${brightnessPct}%` : '已关闭'
})
const climate = (hvacMode = 'cool', targetTemp = 24, currentTemp = 24.6) => ({
  domain: 'climate',
  source: 'local',
  available: true,
  on: hvacMode !== 'off',
  hvacMode,
  targetTemp,
  currentTemp,
  fanSpeed: 'auto',
  stateText: hvacMode === 'off' ? '已关闭' : `制冷 ${targetTemp}°C`
})
const cover = (positionPct = 65) => ({
  domain: 'cover',
  source: 'local',
  available: true,
  on: positionPct > 0,
  positionPct,
  stateText: `开合 ${positionPct}%`
})
const sensor = (numericValue: number, unit: string, text: string) => ({
  domain: 'sensor',
  source: 'local',
  available: true,
  on: true,
  numericValue,
  unit,
  stateText: text
})
const binary = (on: boolean, text: string) => ({
  domain: 'binary_sensor',
  source: 'local',
  available: true,
  on,
  stateText: text
})
const camera = () => ({
  domain: 'camera',
  source: 'local',
  available: true,
  on: true,
  stateText: '在线'
})
const lock = () => ({
  domain: 'lock',
  source: 'local',
  available: true,
  on: false,
  stateText: '已上锁'
})
const valve = (on = true) => ({
  domain: 'valve',
  source: 'local',
  available: true,
  on,
  stateText: on ? '开启' : '关闭'
})
const switchV = (on = true) => ({
  domain: 'switch',
  source: 'local',
  available: true,
  on,
  stateText: on ? '已开启' : '已关闭'
})

const mkItems = (floorKey: string) => {
  let seq = 0
  return (
    roomId: string,
    productName: string,
    pointType: number,
    x: number,
    y: number,
    deviceVisual: Record<string, any>,
    remark?: string
  ) => {
    seq += 1
    return {
      id: `demo-${floorKey}-${seq}`,
      roomId,
      productName,
      productModel: 'DEMO',
      unit: '个',
      quantity: 1,
      pointType,
      posX: x,
      posY: y,
      x,
      y,
      remark: remark || '',
      deviceVisual
    }
  }
}

const buildFloor1 = (): OfficeDemoFloor => {
  wallSeq = 0
  const items: any[] = []
  const addF1 = mkItems('f1')
  const it = (...args: Parameters<typeof addF1>) => {
    items.push(addF1(...args))
  }
  const rooms = [
    rectRoom('f1-server', '服务器机房', 0, 0, 600, 900),
    rectRoom('f1-meeting', '大会议室', 600, 0, 900, 900),
    rectRoom('f1-openA', '开放办公区 A', 1500, 0, 1500, 900),
    rectRoom('f1-corridor', '主走廊', 0, 900, 3000, 300),
    rectRoom('f1-reception', '前台接待', 0, 1200, 800, 600),
    rectRoom('f1-openB', '开放办公区 B', 800, 1200, 900, 600),
    rectRoom('f1-pantry', '茶水间', 1700, 1200, 450, 600),
    rectRoom('f1-bath', '卫生间', 2150, 1200, 350, 600),
    rectRoom('f1-storage', '储物间', 2500, 1200, 500, 600)
  ]
  const walls = [
    wall(0, 0, 3000, 0, [win(0.1, 150, 1.4), win(0.35, 360, 1.7), win(0.74, 640, 1.7)], 0.24),
    wall(3000, 0, 3000, 1800, [win(0.25, 260, 1.6), win(0.5, 260, 1.6), win(0.76, 220, 1.6)], 0.24),
    wall(3000, 1800, 0, 1800, [win(0.14, 280, 1.6), win(0.36, 280, 1.6), win(0.68, 260, 1.4), win(0.87, 200, 1.4)], 0.24),
    wall(0, 1800, 0, 0, [win(0.3, 260, 1.6), win(0.66, 260, 1.6)], 0.24),
    // 房间与走廊隔墙
    wall(0, 900, 3000, 900, [door(0.1, 95), door(0.38, 110), door(0.75, 130)], 0.14),
    wall(0, 1200, 3000, 1200, [door(0.16, 110), door(0.44, 100), door(0.62, 85), door(0.775, 80), door(0.917, 80)], 0.14),
    // 上层房间隔墙
    wall(600, 0, 600, 900, [], 0.14),
    wall(1500, 0, 1500, 900, [], 0.14),
    // 下层房间隔墙
    wall(800, 1200, 800, 1800, [], 0.14),
    wall(1700, 1200, 1700, 1800, [], 0.14),
    wall(2150, 1200, 2150, 1800, [], 0.14),
    wall(2500, 1200, 2500, 1800, [], 0.14),
    // 走廊端头玻璃隔断（实墙）
    wall(0, 900, 0, 1200, [], 0.24),
    wall(3000, 900, 3000, 1200, [], 0.24)
  ]

  // ===== 服务器机房 =====
  it('f1-server', '机房主灯', 1, 180, 300, light(true, 88, 5000), '机房')
  it('f1-server', '机房主灯', 1, 420, 300, light(true, 88, 5000), '机房')
  it('f1-server', '机房精密空调', 6, 300, 760, climate('cool', 22, 23.2), '机房')
  it('f1-server', '机房温湿度传感器', 4, 120, 120, sensor(22.8, '°C', '22.8°C · 45%RH'), '机房')
  it('f1-server', '机房温湿度传感器', 4, 480, 120, sensor(23.0, '°C', '23.0°C · 46%RH'), '机房')
  it('f1-server', '机房烟感', 4, 300, 180, binary(false, '正常'), '机房')
  it('f1-server', '机房水浸传感器', 4, 300, 860, binary(false, '无漏水'), '机房')
  it('f1-server', '机房门禁', 8, 300, 890, lock(), '机房')
  it('f1-server', '机房无线 AP', 8, 520, 450, switchV(true), '机房')
  // ===== 大会议室 =====
  it('f1-meeting', '会议灯带', 1, 820, 300, light(true, 80, 4000), '会议')
  it('f1-meeting', '会议灯带', 1, 1280, 300, light(true, 80, 4000), '会议')
  it('f1-meeting', '会议室中央空调', 6, 1050, 450, climate('cool', 24, 24.5), '会议')
  it('f1-meeting', '会议室电动卷帘', 5, 1050, 40, cover(45), '会议')
  it('f1-meeting', '会议室温湿度传感器', 4, 700, 140, sensor(24.2, '°C', '24.2°C · 50%RH'), '会议')
  it('f1-meeting', '会议室烟感', 4, 1050, 200, binary(false, '正常'), '会议')
  it('f1-meeting', '会议中控面板', 7, 1480, 870, switchV(true), '会议')
  // ===== 开放办公区 A =====
  it('f1-openA', '办公灯盘', 1, 1800, 220, light(true, 85, 4500), '办公A')
  it('f1-openA', '办公灯盘', 1, 2100, 220, light(true, 85, 4500), '办公A')
  it('f1-openA', '办公灯盘', 1, 2400, 220, light(true, 85, 4500), '办公A')
  it('f1-openA', '办公灯盘', 1, 2700, 220, light(true, 85, 4500), '办公A')
  it('f1-openA', '办公灯盘', 1, 2000, 650, light(false, 85, 4500), '办公A')
  it('f1-openA', '办公灯盘', 1, 2550, 650, light(false, 85, 4500), '办公A')
  it('f1-openA', '开放区中央空调', 6, 2250, 450, climate('cool', 25, 25.6), '办公A')
  it('f1-openA', '东侧电动窗帘', 5, 2960, 450, cover(75), '办公A')
  it('f1-openA', '开放区温湿度传感器', 4, 1600, 800, sensor(25.3, '°C', '25.3°C · 52%RH'), '办公A')
  it('f1-openA', '开放区烟感', 4, 2250, 130, binary(false, '正常'), '办公A')
  it('f1-openA', '开放区无线 AP', 8, 2250, 560, switchV(true), '办公A')
  // ===== 主走廊 =====
  it('f1-corridor', '走廊筒灯', 1, 500, 1050, light(true, 70, 3500), '走廊')
  it('f1-corridor', '走廊筒灯', 1, 1200, 1050, light(true, 70, 3500), '走廊')
  it('f1-corridor', '走廊筒灯', 1, 1900, 1050, light(true, 70, 3500), '走廊')
  it('f1-corridor', '走廊筒灯', 1, 2600, 1050, light(true, 70, 3500), '走廊')
  it('f1-corridor', '走廊监控', 8, 1500, 1050, camera(), '走廊')
  it('f1-corridor', '走廊无线 AP', 8, 2200, 1050, switchV(true), '走廊')
  it('f1-corridor', '走廊烟感', 4, 900, 1050, binary(false, '正常'), '走廊')
  // ===== 前台接待 =====
  it('f1-reception', '前台灯膜', 1, 250, 1380, light(true, 90, 3800), '前台')
  it('f1-reception', '前台灯膜', 1, 560, 1380, light(true, 90, 3800), '前台')
  it('f1-reception', '前台中央空调', 6, 400, 1500, climate('cool', 24, 24.4), '前台')
  it('f1-reception', '入口电动门帘', 5, 400, 1220, cover(30), '前台')
  it('f1-reception', '主入口门禁', 8, 400, 1210, lock(), '前台')
  it('f1-reception', '前台监控', 8, 720, 1700, camera(), '前台')
  it('f1-reception', '前台中控屏', 7, 80, 1280, switchV(true), '前台')
  it('f1-reception', '前台温湿度传感器', 4, 700, 1650, sensor(24.0, '°C', '24.0°C · 48%RH'), '前台')
  // ===== 开放办公区 B =====
  it('f1-openB', '办公灯盘', 1, 1000, 1420, light(true, 85, 4500), '办公B')
  it('f1-openB', '办公灯盘', 1, 1250, 1420, light(true, 85, 4500), '办公B')
  it('f1-openB', '办公灯盘', 1, 1500, 1420, light(true, 85, 4500), '办公B')
  it('f1-openB', '开放式中央空调', 6, 1250, 1500, climate('cool', 25, 25.4), '办公B')
  it('f1-openB', '南侧电动窗帘', 5, 1250, 1770, cover(60), '办公B')
  it('f1-openB', '办公区温湿度传感器', 4, 850, 1280, sensor(25.1, '°C', '25.1°C · 51%RH'), '办公B')
  it('f1-openB', '办公区烟感', 4, 1250, 1280, binary(false, '正常'), '办公B')
  it('f1-openB', '办公区无线 AP', 8, 1620, 1280, switchV(true), '办公B')
  // ===== 茶水间 =====
  it('f1-pantry', '茶水间灯', 1, 1930, 1380, light(true, 82, 4000), '茶水间')
  it('f1-pantry', '茶水间烟感', 4, 1930, 1260, binary(false, '正常'), '茶水间')
  it('f1-pantry', '茶水间水浸传感器', 4, 1930, 1680, binary(false, '无漏水'), '茶水间')
  it('f1-pantry', '茶水间进水阀', 8, 1900, 1240, valve(true), '茶水间')
  it('f1-pantry', '茶水间温湿度传感器', 4, 2080, 1600, sensor(24.8, '°C', '24.8°C · 55%RH'), '茶水间')
  // ===== 卫生间 =====
  it('f1-bath', '卫生间灯', 1, 2325, 1450, light(true, 78, 4000), '卫生间')
  it('f1-bath', '卫生间水浸传感器', 4, 2325, 1750, binary(false, '无漏水'), '卫生间')
  it('f1-bath', '卫生间进水阀', 8, 2220, 1700, valve(true), '卫生间')
  it('f1-bath', '卫生间烟感', 4, 2325, 1280, binary(false, '正常'), '卫生间')
  // ===== 储物间 =====
  it('f1-storage', '储物间灯', 1, 2750, 1500, light(false, 80, 4200), '储物间')
  it('f1-storage', '储物间门禁', 8, 2750, 1230, lock(), '储物间')
  it('f1-storage', '储物间烟感', 4, 2750, 1700, binary(false, '正常'), '储物间')

  return {
    id: 910001,
    name: '1F · 综合办公区',
    floorIndex: 1,
    floorplan: {
      id: 910001,
      name: '1F 平面',
      imageWidth: 3000,
      imageHeight: 1800,
      scaleRatio: 100,
      ceilingHeight: 3.2
    },
    rooms,
    walls,
    items
  }
}

const buildFloor2 = (): OfficeDemoFloor => {
  wallSeq = 1000
  const items: any[] = []
  const addF2 = mkItems('f2')
  const it = (...args: Parameters<typeof addF2>) => {
    items.push(addF2(...args))
  }
  const rooms = [
    rectRoom('f2-manager', '经理办公室', 0, 0, 700, 700),
    rectRoom('f2-meeting2', '小会议室', 700, 0, 700, 700),
    rectRoom('f2-openC', '开放办公区 C', 1400, 0, 1000, 700),
    rectRoom('f2-corridor', '二层走廊', 0, 700, 2400, 300),
    rectRoom('f2-lounge', '休闲区', 0, 1000, 700, 500),
    rectRoom('f2-booth', '电话间', 700, 1000, 450, 500),
    rectRoom('f2-openD', '开放办公区 D', 1150, 1000, 1250, 500)
  ]
  const walls = [
    wall(0, 0, 2400, 0, [win(0.14, 240, 1.7), win(0.44, 280, 1.4), win(0.78, 420, 1.7)], 0.24),
    wall(2400, 0, 2400, 1500, [win(0.3, 240, 1.6), win(0.7, 220, 1.6)], 0.24),
    wall(2400, 1500, 0, 1500, [win(0.14, 240, 1.6), win(0.3, 180, 1.4), win(0.64, 380, 1.6)], 0.24),
    wall(0, 1500, 0, 0, [win(0.28, 220, 1.6), win(0.72, 220, 1.6)], 0.24),
    wall(0, 700, 2400, 700, [door(0.14, 100), door(0.42, 100), door(0.76, 120)], 0.14),
    wall(0, 1000, 2400, 1000, [door(0.14, 120), door(0.385, 85), door(0.62, 110)], 0.14),
    wall(700, 0, 700, 700, [], 0.14),
    wall(1400, 0, 1400, 700, [], 0.14),
    wall(700, 1000, 700, 1500, [], 0.14),
    wall(1150, 1000, 1150, 1500, [], 0.14),
    wall(0, 700, 0, 1000, [], 0.24),
    wall(2400, 700, 2400, 1000, [], 0.24)
  ]
  // ===== 经理办公室 =====
  it('f2-manager', '经理室主灯', 1, 350, 260, light(true, 86, 3800), '经理室')
  it('f2-manager', '经理室中央空调', 6, 350, 350, climate('cool', 24, 24.2), '经理室')
  it('f2-manager', '经理室电动窗帘', 5, 350, 40, cover(40), '经理室')
  it('f2-manager', '经理室温湿度传感器', 4, 620, 620, sensor(23.8, '°C', '23.8°C · 47%RH'), '经理室')
  it('f2-manager', '经理室烟感', 4, 350, 120, binary(false, '正常'), '经理室')
  it('f2-manager', '经理室中控面板', 7, 650, 660, switchV(true), '经理室')
  // ===== 小会议室 =====
  it('f2-meeting2', '小会议灯膜', 1, 1050, 220, light(true, 82, 4000), '小会议')
  it('f2-meeting2', '小会议灯膜', 1, 1050, 480, light(true, 82, 4000), '小会议')
  it('f2-meeting2', '小会议室中央空调', 6, 1050, 350, climate('cool', 24, 24.6), '小会议')
  it('f2-meeting2', '小会议室卷帘', 5, 1050, 40, cover(55), '小会议')
  it('f2-meeting2', '小会议烟感', 4, 1050, 130, binary(false, '正常'), '小会议')
  // ===== 开放办公区 C =====
  it('f2-openC', '办公灯盘', 1, 1600, 180, light(true, 85, 4500), '办公C')
  it('f2-openC', '办公灯盘', 1, 1900, 180, light(true, 85, 4500), '办公C')
  it('f2-openC', '办公灯盘', 1, 2200, 180, light(true, 85, 4500), '办公C')
  it('f2-openC', '办公灯盘', 1, 1800, 520, light(false, 85, 4500), '办公C')
  it('f2-openC', '办公C区中央空调', 6, 1900, 350, climate('cool', 25, 25.5), '办公C')
  it('f2-openC', '北侧电动窗帘', 5, 1900, 40, cover(70), '办公C')
  it('f2-openC', '办公C区温湿度传感器', 4, 2280, 620, sensor(25.2, '°C', '25.2°C · 50%RH'), '办公C')
  it('f2-openC', '办公C区烟感', 4, 1500, 620, binary(false, '正常'), '办公C')
  it('f2-openC', '办公C区无线 AP', 8, 2050, 620, switchV(true), '办公C')
  // ===== 二层走廊 =====
  it('f2-corridor', '二层筒灯', 1, 450, 850, light(true, 70, 3500), '二层走廊')
  it('f2-corridor', '二层筒灯', 1, 1250, 850, light(true, 70, 3500), '二层走廊')
  it('f2-corridor', '二层筒灯', 1, 2050, 850, light(true, 70, 3500), '二层走廊')
  it('f2-corridor', '二层监控', 8, 1600, 850, camera(), '二层走廊')
  it('f2-corridor', '二层烟感', 4, 800, 850, binary(false, '正常'), '二层走廊')
  // ===== 休闲区 =====
  it('f2-lounge', '休闲区光源', 1, 250, 1180, light(true, 75, 3200), '休闲区')
  it('f2-lounge', '休闲区光源', 1, 480, 1320, light(true, 75, 3200), '休闲区')
  it('f2-lounge', '休闲区中央空调', 6, 350, 1250, climate('cool', 25, 25.0), '休闲区')
  it('f2-lounge', '休闲区电动窗帘', 5, 350, 1030, cover(80), '休闲区')
  it('f2-lounge', '休闲区烟感', 4, 350, 1450, binary(false, '正常'), '休闲区')
  // ===== 电话间 =====
  it('f2-booth', '电话间灯', 1, 925, 1200, light(true, 70, 3500), '电话间')
  it('f2-booth', '电话间灯', 1, 925, 1380, light(true, 70, 3500), '电话间')
  it('f2-booth', '电话间新风', 6, 925, 1120, climate('fan', 26, 25.4), '电话间')
  it('f2-booth', '电话间烟感', 4, 925, 1450, binary(false, '正常'), '电话间')
  // ===== 开放办公区 D =====
  it('f2-openD', '办公灯盘', 1, 1300, 1120, light(true, 85, 4500), '办公D')
  it('f2-openD', '办公灯盘', 1, 1600, 1120, light(true, 85, 4500), '办公D')
  it('f2-openD', '办公灯盘', 1, 1900, 1120, light(true, 85, 4500), '办公D')
  it('f2-openD', '办公灯盘', 1, 2200, 1120, light(true, 85, 4500), '办公D')
  it('f2-openD', '办公灯盘', 1, 1600, 1400, light(false, 85, 4500), '办公D')
  it('f2-openD', '办公灯盘', 1, 2100, 1400, light(false, 85, 4500), '办公D')
  it('f2-openD', '办公D区中央空调', 6, 1750, 1250, climate('cool', 25, 25.3), '办公D')
  it('f2-openD', '南侧电动窗帘', 5, 1750, 1470, cover(65), '办公D')
  it('f2-openD', '办公D区温湿度传感器', 4, 1220, 1440, sensor(25.0, '°C', '25.0°C · 51%RH'), '办公D')
  it('f2-openD', '办公D区烟感', 4, 2320, 1060, binary(false, '正常'), '办公D')
  it('f2-openD', '办公D区无线 AP', 8, 2320, 1440, switchV(true), '办公D')

  return {
    id: 910002,
    name: '2F · 管理办公区',
    floorIndex: 2,
    floorplan: {
      id: 910002,
      name: '2F 平面',
      imageWidth: 2400,
      imageHeight: 1500,
      scaleRatio: 100,
      ceilingHeight: 3.2
    },
    rooms,
    walls,
    items
  }
}

/** 生成内置办公演示方案（每次返回新对象，避免本地控制污染缓存） */
export const buildOfficeDemo = (): OfficeDemoPlan => ({
  id: 'office-demo-v1',
  planName: '办公总部数字孪生示例（内置演示）',
  floors: [buildFloor1(), buildFloor2()]
})

/** 取某层的平面图占位：1x1 透明 PNG，避免向网络请求图片（3D 场景不依赖底图） */
export const DEMO_FLOORPLAN_IMAGE =
  'data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7'