-- 品牌知识库配置
--
-- 背景：每个品牌可以有自己的知识库（产品手册、安装规范、常见故障），
-- 方便合作伙伴在后台直接问，不用翻 PDF。
--
-- 关键设计决策：**我们不部署知识库引擎**。
-- WeKnora 官方要求 4 核 8G 起步（推荐 16G，docreader 带 LibreOffice + Playwright 很吃内存），
-- 而那和「不能给主项目增加太多内存」直接冲突。
-- 所以这里只存「怎么连」：品牌方（或客户）自己部署一套 WeKnora，
-- 把地址和 API Key 填进来，我们转发提问、把答案取回来。主项目内存零增量。
--
-- 认证用 WeKnora 的 API Key（X-API-Key），不用 JWT：
-- 官方明确建议服务端集成走 API Key，且可以按能力（retrieve/chat/ingest）细粒度授权。
-- tenant_id 用来区分 WeKnora 里的「空间」——一个空间可以装多个知识库，
-- 多品牌共用一套 WeKnora 时靠这个隔离。

CREATE TABLE IF NOT EXISTS brand_kb_config (
    id                BIGINT        NOT NULL PRIMARY KEY,
    tenant_id         BIGINT        NOT NULL DEFAULT 1,
    brand_id          BIGINT,                                   -- 关联 brand，空表示「公共知识库」
    name              VARCHAR(64)   NOT NULL,
    base_url          VARCHAR(255)  NOT NULL,                   -- 例：https://kb.example.com:8080
    api_key           VARCHAR(512)  NOT NULL,                   -- 加密存储，接口返回时掩码
    weknora_tenant_id VARCHAR(64),                              -- WeKnora 空间 ID（X-Tenant-ID）
    knowledge_base_ids TEXT,                                    -- JSON 数组，限定可问的知识库
    enabled           BOOLEAN       NOT NULL DEFAULT TRUE,
    remark            VARCHAR(255),
    creator           VARCHAR(64),
    updater           VARCHAR(64),
    create_time       TIMESTAMP     NOT NULL DEFAULT NOW(),
    update_time       TIMESTAMP     NOT NULL DEFAULT NOW(),
    deleted           SMALLINT      NOT NULL DEFAULT 0
);

COMMENT ON TABLE brand_kb_config IS '品牌知识库配置：只存连接信息，知识库引擎由品牌方自行部署';
COMMENT ON COLUMN brand_kb_config.brand_id IS '关联 brand；NULL 表示全品牌公共知识库';
COMMENT ON COLUMN brand_kb_config.api_key IS 'WeKnora API Key，加密存储，接口返回掩码';
COMMENT ON COLUMN brand_kb_config.weknora_tenant_id IS 'WeKnora 空间 ID，多品牌共用一套服务时用于隔离';
COMMENT ON COLUMN brand_kb_config.knowledge_base_ids IS '限定可检索的知识库 ID，JSON 数组；空表示该空间下全部';

-- 同一品牌下配置名不重复（同一 WeKnora 实例可以配多条，比如「产品库」和「故障库」分开）
CREATE UNIQUE INDEX IF NOT EXISTS uk_brand_kb_config_name
    ON brand_kb_config (tenant_id, brand_id, name)
    WHERE deleted = 0;

CREATE INDEX IF NOT EXISTS idx_brand_kb_config_brand
    ON brand_kb_config (tenant_id, brand_id)
    WHERE deleted = 0;

-- 菜单：知识库（一级目录）
-- 号段 902600 是查过 system_menu 实际最大值（902405）之后选的；
-- 之前用 901600 撞了「图片管理」，而 ON CONFLICT DO NOTHING 让插入静默失败 —— 排查了一轮。
INSERT INTO system_menu (id, name, permission, type, sort, parent_id, path, icon, component,
                         component_name, status, visible, keep_alive, always_show,
                         creator, create_time, update_time, deleted)
VALUES
    (902600, '品牌知识库', '', 1, 100, 0, '/kb', 'ep:reading', NULL, NULL, 0, TRUE, TRUE, TRUE,
     'admin', NOW(), NOW(), 0),
    (902601, '知识问答', 'saas:kb:chat:query', 2, 1, 902600, 'chat', 'ep:chat-dot-round', 'saas/kb/chat/index',
     'SaasKbChat', 0, TRUE, TRUE, TRUE, 'admin', NOW(), NOW(), 0),
    (902602, '知识库配置', 'saas:kb:config:query', 2, 2, 902600, 'config', 'ep:setting', 'saas/kb/config/index',
     'SaasKbConfig', 0, TRUE, TRUE, TRUE, 'admin', NOW(), NOW(), 0),
    (902603, '配置新增', 'saas:kb:config:create', 3, 1, 902602, '', '', '', '', 0, TRUE, TRUE, TRUE,
     'admin', NOW(), NOW(), 0),
    (902604, '配置修改', 'saas:kb:config:update', 3, 2, 902602, '', '', '', '', 0, TRUE, TRUE, TRUE,
     'admin', NOW(), NOW(), 0),
    (902605, '配置删除', 'saas:kb:config:delete', 3, 3, 902602, '', '', '', '', 0, TRUE, TRUE, TRUE,
     'admin', NOW(), NOW(), 0),
    (902606, '连接测试', 'saas:kb:config:test', 3, 4, 902602, '', '', '', '', 0, TRUE, TRUE, TRUE,
     'admin', NOW(), NOW(), 0)
ON CONFLICT (id) DO NOTHING;
