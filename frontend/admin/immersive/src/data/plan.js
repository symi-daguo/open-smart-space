// 户型数据：1 单位 = 1cm，画布 1440 x 1000
// ★ 运行时引导优先：smart-space 分享页带 token 进来时，用真实方案数据覆盖内置演示户型。
//   拿不到 token / 请求失败 → 自动回落到下面的内置演示数据（离线也能打开）。
const __boot = typeof window !== 'undefined' ? window.__homeplanBoot : null;
export const PLAN = __boot?.PLAN || {
  id: 'homeplan-demo-138',
  name: '大锅样板间',
  meta: '三室两厅 · 138㎡ · 1F',
  width: 1440,
  height: 1000,
};

export const ROOMS = __boot?.ROOMS || [
  { id: 'balcony', name: '阳台', x: 60, y: 60, w: 580, h: 110, kind: 'outdoor', temp: 19.2, humidity: 54 },
  { id: 'kitchen', name: '厨房', x: 60, y: 170, w: 280, h: 300, temp: 22.6, humidity: 52 },
  { id: 'dining', name: '餐厅', x: 340, y: 170, w: 300, h: 300, temp: 23.4, humidity: 48 },
  { id: 'master', name: '主卧', x: 640, y: 170, w: 360, h: 300, temp: 24.1, humidity: 46 },
  { id: 'masterBath', name: '主卫', x: 1000, y: 170, w: 380, h: 300, temp: 24.8, humidity: 62 },
  { id: 'living', name: '客厅', x: 60, y: 470, w: 580, h: 470, temp: 23.8, humidity: 48 },
  { id: 'corridor', name: '走廊', x: 640, y: 470, w: 740, h: 100, temp: 23.2, humidity: 47 },
  { id: 'bed2', name: '次卧', x: 640, y: 570, w: 360, h: 370, temp: 23.6, humidity: 49 },
  { id: 'study', name: '书房', x: 1000, y: 570, w: 380, h: 370, temp: 23.9, humidity: 45 },
];

// 门窗洞：axis=h 表示沿 x 轴，at 为 y；axis=v 表示沿 y 轴，at 为 x
export const OPENINGS = __boot?.OPENINGS || [
  { type: 'sliding', axis: 'h', at: 170, from: 380, to: 520, panels: 3 },
  { type: 'door', axis: 'v', at: 340, from: 280, to: 380, hinge: 'start', swing: 1 },
  { type: 'open', axis: 'h', at: 470, from: 380, to: 560 },
  { type: 'open', axis: 'v', at: 640, from: 480, to: 560 },
  { type: 'door', axis: 'h', at: 470, from: 760, to: 840, hinge: 'start', swing: -1 },
  { type: 'door', axis: 'h', at: 470, from: 1120, to: 1200, hinge: 'start', swing: -1 },
  { type: 'door', axis: 'h', at: 570, from: 760, to: 840, hinge: 'start', swing: 1 },
  { type: 'door', axis: 'h', at: 570, from: 1100, to: 1180, hinge: 'start', swing: 1 },
  { type: 'entry', axis: 'v', at: 1380, from: 480, to: 560, hinge: 'start', swing: -1 },
  { type: 'window', axis: 'h', at: 60, from: 100, to: 600 },
  { type: 'window', axis: 'v', at: 60, from: 250, to: 350 },
  { type: 'window', axis: 'v', at: 60, from: 620, to: 880 },
  { type: 'window', axis: 'h', at: 170, from: 700, to: 940 },
  { type: 'window', axis: 'h', at: 170, from: 1060, to: 1300 },
  { type: 'window', axis: 'h', at: 940, from: 720, to: 920 },
  { type: 'window', axis: 'v', at: 1380, from: 620, to: 880 },
];

export const FURNITURE = __boot?.FURNITURE || [
  // 客厅
  { t: 'rug', x: 140, y: 600, w: 330, h: 300 },
  { t: 'sofa', x: 165, y: 620, w: 280, h: 94 },
  { t: 'coffee', x: 215, y: 762, w: 175, h: 88 },
  { t: 'tv', x: 185, y: 890, w: 250, h: 36 },
  { t: 'armchair', x: 486, y: 700, w: 86, h: 86, rot: -12 },
  { t: 'plant', x: 596, y: 892, r: 26 },
  { t: 'plant', x: 96, y: 500, r: 18 },
  { t: 'sideboard', x: 78, y: 480, w: 40, h: 120 },

  // 餐厅
  { t: 'table', x: 420, y: 272, w: 150, h: 108 },
  { t: 'chair', x: 452, y: 232, w: 44, h: 44 },
  { t: 'chair', x: 508, y: 232, w: 44, h: 44 },
  { t: 'chair', x: 452, y: 382, w: 44, h: 44 },
  { t: 'chair', x: 508, y: 382, w: 44, h: 44 },
  { t: 'sideboard', x: 592, y: 320, w: 38, h: 110 },
  { t: 'plant', x: 362, y: 196, r: 17 },

  // 厨房
  { t: 'counter', x: 68, y: 180, w: 62, h: 280 },
  { t: 'counter', x: 68, y: 180, w: 250, h: 60, sink: false },
  { t: 'sink', x: 99, y: 300, r: 19 },
  { t: 'stove', x: 99, y: 396, r: 21 },
  { t: 'fridge', x: 262, y: 180, w: 66, h: 74 },

  // 主卧
  { t: 'bed', x: 722, y: 232, w: 190, h: 206 },
  { t: 'nightstand', x: 686, y: 236, w: 30, h: 42 },
  { t: 'nightstand', x: 918, y: 236, w: 30, h: 42 },
  { t: 'wardrobe', x: 650, y: 190, w: 46, h: 268 },
  { t: 'bench', x: 762, y: 452, w: 110, h: 22 },

  // 主卫
  { t: 'tub', x: 1024, y: 190, w: 148, h: 82 },
  { t: 'doubleSink', x: 1206, y: 182, w: 150, h: 56 },
  { t: 'toilet', x: 1032, y: 378, w: 56, h: 72 },
  { t: 'shower', x: 1248, y: 306, w: 112, h: 132 },

  // 次卧
  { t: 'bed', x: 700, y: 636, w: 172, h: 202 },
  { t: 'nightstand', x: 664, y: 640, w: 28, h: 40 },
  { t: 'wardrobe', x: 930, y: 592, w: 52, h: 232 },
  { t: 'desk', x: 676, y: 876, w: 168, h: 50 },
  { t: 'rug', x: 660, y: 610, w: 250, h: 250 },

  // 书房
  { t: 'desk', x: 1112, y: 754, w: 224, h: 70 },
  { t: 'chair', x: 1196, y: 832, w: 58, h: 58 },
  { t: 'shelf', x: 1332, y: 596, w: 44, h: 262 },
  { t: 'daybed', x: 1024, y: 596, w: 124, h: 68 },
  { t: 'plant', x: 1030, y: 900, r: 22 },

  // 走廊
  { t: 'runner', x: 700, y: 502, w: 560, h: 38 },
  { t: 'console', x: 880, y: 476, w: 130, h: 24 },
  { t: 'shoeCabinet', x: 1294, y: 476, w: 74, h: 28 },
  { t: 'shoeCabinet', x: 1294, y: 536, w: 74, h: 28 },

  // 阳台
  { t: 'washer', x: 92, y: 78, w: 62, h: 66 },
  { t: 'washer', x: 162, y: 78, w: 62, h: 66 },
  { t: 'plant', x: 540, y: 112, r: 22 },
  { t: 'plant', x: 590, y: 112, r: 16 },
  { t: 'dryer', x: 300, y: 74, w: 170, h: 20 },
];
