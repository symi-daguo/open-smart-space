-- 大屏内容配置（哪些卡片/图表要显示，不是写死的）
--
-- 为什么用「一行一个组件」而不是一坨 JSON：
--   JSON 存配置看着省事，但改一项要读整块、改整块、写整块，
--   将来要加「按门店配不同大屏」时几乎没法查（得解析每行 JSON）。
--   行式存储能直接 where，也能给单行加 enabled/sort 而不动别的。
--
-- 组件分三类：
--   kpi   —— 顶部数字卡
--   chart —— 图表区（占中间大块）
--   panel —— 底部长条面板
-- 排序按 sort 升序；同一类里按 sort 排。

-- 部署提示：这个文件要整体重跑才完整。
--   组件清单（11 行）决定大屏显示哪些卡片 —— 少一行就少一张卡，
--   而前端不会报错，只是那张卡永远不出现（isOn 恒 false），很难发现。
--   改组件清单时同步改这里，别只在库里 INSERT。

CREATE TABLE IF NOT EXISTS screen_widget_config (
    id          BIGINT       NOT NULL PRIMARY KEY,
    tenant_id   BIGINT       NOT NULL DEFAULT 1,
    widget_key  VARCHAR(64)  NOT NULL,          -- 稳定标识，代码里按它取数
    widget_type VARCHAR(16)  NOT NULL,          -- kpi / chart / panel
    label       VARCHAR(64)  NOT NULL,          -- 后台显示的名字
    enabled     BOOLEAN      NOT NULL DEFAULT TRUE,
    sort        INT          NOT NULL DEFAULT 0,
    remark      VARCHAR(255),
    creator     VARCHAR(64),
    create_time TIMESTAMP    NOT NULL DEFAULT NOW(),
    update_time TIMESTAMP    NOT NULL DEFAULT NOW(),
    updater     VARCHAR(64),
    deleted     SMALLINT     NOT NULL DEFAULT 0
);

COMMENT ON TABLE screen_widget_config IS '大屏组件开关：谁显示、什么顺序，后台可改';
COMMENT ON COLUMN screen_widget_config.widget_key IS '稳定标识（energy.power 等），改 label 不影响代码';

CREATE UNIQUE INDEX IF NOT EXISTS uk_screen_widget_key
    ON screen_widget_config (tenant_id, widget_key)
    WHERE deleted = 0;

-- 默认全开（客户装完就能用，想精简再去关）
INSERT INTO screen_widget_config
    (id, tenant_id, widget_key, widget_type, label, enabled, sort, creator, create_time, update_time, updater, deleted)
VALUES
    (9100000000000001001, 1, 'energy.power',      'kpi',   '当前总功率',   TRUE, 10, 'admin', NOW(), NOW(), 'admin', 0),
    (9100000000000001002, 1, 'energy.total',      'kpi',   '累计电量',     TRUE, 20, 'admin', NOW(), NOW(), 'admin', 0),
    (9100000000000001003, 1, 'device.count',      'kpi',   '设备总数',     TRUE, 30, 'admin', NOW(), NOW(), 'admin', 0),
    (9100000000000001004, 1, 'device.online',     'kpi',   '设备在线',     TRUE, 40, 'admin', NOW(), NOW(), 'admin', 0),
    (9100000000000001005, 1, 'aftersale.pending', 'kpi',   '待处理工单',   TRUE, 50, 'admin', NOW(), NOW(), 'admin', 0),
    (9100000000000001006, 1, 'project.unsigned',  'kpi',   '未签约项目',   TRUE, 60, 'admin', NOW(), NOW(), 'admin', 0),
    (9100000000000001011, 1, 'chart.domain',      'chart', '设备类型分布', TRUE, 10, 'admin', NOW(), NOW(), 'admin', 0),
    (9100000000000001012, 1, 'chart.trend',       'chart', '30 天趋势',    TRUE, 20, 'admin', NOW(), NOW(), 'admin', 0),
    (9100000000000001021, 1, 'panel.aftersale',   'panel', '售后工单面板', TRUE, 10, 'admin', NOW(), NOW(), 'admin', 0),
    (9100000000000001022, 1, 'panel.todo',        'panel', '待办提醒',     TRUE, 20, 'admin', NOW(), NOW(), 'admin', 0),
    (9100000000000001031, 1, 'panel.devices',     'panel', '设备状态',     TRUE, 15, 'admin', NOW(), NOW(), 'admin', 0)
ON CONFLICT (id) DO NOTHING;

-- 后台配置菜单（挂在「大屏」下面；如果不用后台改，也可以直接改库）
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component,
                         component_name, status, visible, keep_alive, always_show,
                         creator, create_time, update_time, deleted)
VALUES
    (902700, '大屏配置', 'saas:screen:config:query', 2, 90, 901000, 'screen-config', 'ep:monitor',
     'saas/screen/config/index', 'SaasScreenConfig', 0, TRUE, TRUE, TRUE,
     'admin', NOW(), NOW(), 0)
ON CONFLICT (id) DO NOTHING;

-- 已有库里这一行可能还是 status=1（停用，页面进不去）。
-- ON CONFLICT DO NOTHING 只保证「不报错」，**不会更新已有行** —— 所以这里显式纠正。
UPDATE system_menu SET status = 0, visible = TRUE,
       component = 'saas/screen/config/index', path = 'screen-config'
WHERE id = 902700;

-- 按钮权限：菜单上的 permission 只负责「前端显示不显示这个菜单」，
-- 接口能不能调由 @PreAuthorize 校验的串决定。少了这条，非超管改配置一律 403。
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component,
                         component_name, status, visible, keep_alive, always_show,
                         creator, create_time, update_time, deleted)
VALUES
    (902702, '大屏配置修改', 'saas:screen:config:update', 3, 2, 902700, '', '', '',
     '', 0, TRUE, TRUE, TRUE, 'admin', NOW(), NOW(), 0)
ON CONFLICT (id) DO NOTHING;
