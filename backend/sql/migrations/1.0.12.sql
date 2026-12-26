-- =============================================================================
-- 1.0.12 增量迁移（幂等，可被 deploy/local/up.sh 用 psql -v ON_ERROR_STOP=1 重复执行）
--
-- 覆盖项：
--   1) 乐观锁：plan_main / plan_floorplan / prj_project / prd_product 增加 revision 列（默认 0）
--   2) 新增 plan_share_activity：分享活动时间线（open / page / dwell / receipt / control）
--   3) 新增 ai_usage_record：AI 调用用量账本（按 request_id 幂等）
--   4) 新增 saas_idempotency_record：关键写接口幂等记录（Redis 24h 之外的 DB 兜底）
--   5) 新增 ai_capability_config：AI 能力（llm / asr / ocr）配置
-- 不新增菜单 / 按钮与权限点，复用现有 saas:plan:* / saas:agent:llm:* 权限
-- =============================================================================

-- -------------------- 1) 乐观锁 revision 列（带 to_regclass 守卫） --------------------

DO $$
BEGIN
    IF to_regclass('public.plan_main') IS NOT NULL THEN
        ALTER TABLE public.plan_main ADD COLUMN IF NOT EXISTS revision integer NOT NULL DEFAULT 0;
    END IF;
END $$;

DO $$
BEGIN
    IF to_regclass('public.plan_floorplan') IS NOT NULL THEN
        ALTER TABLE public.plan_floorplan ADD COLUMN IF NOT EXISTS revision integer NOT NULL DEFAULT 0;
    END IF;
END $$;

DO $$
BEGIN
    IF to_regclass('public.prj_project') IS NOT NULL THEN
        ALTER TABLE public.prj_project ADD COLUMN IF NOT EXISTS revision integer NOT NULL DEFAULT 0;
    END IF;
END $$;

DO $$
BEGIN
    IF to_regclass('public.prd_product') IS NOT NULL THEN
        ALTER TABLE public.prd_product ADD COLUMN IF NOT EXISTS revision integer NOT NULL DEFAULT 0;
    END IF;
END $$;

COMMENT ON COLUMN public.plan_main.revision IS '方案乐观锁版本号；快照保存按 expectedRevision 原子递增，冲突时提示刷新';
COMMENT ON COLUMN public.plan_floorplan.revision IS '户型图乐观锁版本号；随快照保存一并递增';
COMMENT ON COLUMN public.prj_project.revision IS '项目乐观锁版本号（预留，供后续并发保存使用）';
COMMENT ON COLUMN public.prd_product.revision IS '产品乐观锁版本号（预留，供后续并发保存使用）';

-- -------------------- 2) plan_share_activity 分享活动时间线 --------------------

CREATE TABLE IF NOT EXISTS public.plan_share_activity (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    share_id bigint NOT NULL,
    plan_id bigint NOT NULL,
    activity_type character varying(16) NOT NULL,
    page_no integer,
    dwell_ms integer,
    detail character varying(255),
    client_ip character varying(64),
    user_agent character varying(255),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'plan_share_activity_pkey'
    ) THEN
        ALTER TABLE public.plan_share_activity ADD CONSTRAINT plan_share_activity_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_plan_share_activity_share
    ON public.plan_share_activity USING btree (tenant_id, share_id, create_time DESC) WHERE (deleted = 0);

CREATE INDEX IF NOT EXISTS idx_plan_share_activity_plan
    ON public.plan_share_activity USING btree (tenant_id, plan_id, create_time DESC) WHERE (deleted = 0);

COMMENT ON TABLE public.plan_share_activity IS '方案分享页活动时间线（打开 / 翻页 / 停留 / 回执 / 设备操作）';
COMMENT ON COLUMN public.plan_share_activity.share_id IS '所属分享记录 plan_share.id';
COMMENT ON COLUMN public.plan_share_activity.plan_id IS '所属方案 plan_main.id（冗余，便于按方案汇总）';
COMMENT ON COLUMN public.plan_share_activity.activity_type IS 'open=打开 page=翻页 dwell=停留 receipt=回执 control=设备操作';
COMMENT ON COLUMN public.plan_share_activity.page_no IS '翻页页码（page 类型使用）';
COMMENT ON COLUMN public.plan_share_activity.dwell_ms IS '本次可见停留时长毫秒（dwell 类型使用）';
COMMENT ON COLUMN public.plan_share_activity.detail IS '活动详情（截断 200 字符；不写客户联系方式 / 留言正文）';
COMMENT ON COLUMN public.plan_share_activity.client_ip IS '来源 IP（仅内部审计，管理端时间线不返回）';
COMMENT ON COLUMN public.plan_share_activity.user_agent IS '浏览器 UA（仅内部审计，管理端时间线不返回）';

-- -------------------- 3) ai_usage_record AI 用量账本 --------------------

CREATE TABLE IF NOT EXISTS public.ai_usage_record (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    user_id bigint,
    scene character varying(32) NOT NULL,
    provider character varying(32),
    model character varying(96),
    request_id character varying(64),
    prompt_tokens integer DEFAULT 0 NOT NULL,
    completion_tokens integer DEFAULT 0 NOT NULL,
    total_tokens integer DEFAULT 0 NOT NULL,
    amount numeric(14,6) DEFAULT 0 NOT NULL,
    currency character varying(8) DEFAULT 'CNY'::character varying NOT NULL,
    status smallint DEFAULT 1 NOT NULL,
    duration_ms integer,
    error_msg character varying(255),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'ai_usage_record_pkey'
    ) THEN
        ALTER TABLE public.ai_usage_record ADD CONSTRAINT ai_usage_record_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_ai_usage_request
    ON public.ai_usage_record USING btree (tenant_id, request_id)
    WHERE (request_id IS NOT NULL AND deleted = 0);

CREATE INDEX IF NOT EXISTS idx_ai_usage_record_time
    ON public.ai_usage_record USING btree (tenant_id, create_time DESC) WHERE (deleted = 0);

COMMENT ON TABLE public.ai_usage_record IS 'AI 调用用量账本（token / 费用 / 成败状态），按 request_id 幂等记账';
COMMENT ON COLUMN public.ai_usage_record.user_id IS '调用后台用户编号；公开 / 匿名调用可为空';
COMMENT ON COLUMN public.ai_usage_record.scene IS '业务场景，如 chat / extract / summary';
COMMENT ON COLUMN public.ai_usage_record.provider IS '模型厂商（openai / ollama / custom 等）';
COMMENT ON COLUMN public.ai_usage_record.model IS '实际模型名';
COMMENT ON COLUMN public.ai_usage_record.request_id IS '调用请求编号；同租户同 requestId 不重复记账';
COMMENT ON COLUMN public.ai_usage_record.prompt_tokens IS '输入 token 数';
COMMENT ON COLUMN public.ai_usage_record.completion_tokens IS '输出 token 数';
COMMENT ON COLUMN public.ai_usage_record.total_tokens IS '总 token 数（空 / 0 时 = prompt + completion）';
COMMENT ON COLUMN public.ai_usage_record.amount IS '本次费用（元，按能力配置单价计算；无配置按 0）';
COMMENT ON COLUMN public.ai_usage_record.currency IS '费用币种，默认 CNY';
COMMENT ON COLUMN public.ai_usage_record.status IS '1=成功 2=失败 3=降级';
COMMENT ON COLUMN public.ai_usage_record.duration_ms IS '调用耗时毫秒';
COMMENT ON COLUMN public.ai_usage_record.error_msg IS '失败 / 降级原因（截断 255）';

-- -------------------- 4) saas_idempotency_record 写接口幂等记录 --------------------

CREATE TABLE IF NOT EXISTS public.saas_idempotency_record (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    idem_key character varying(64) NOT NULL,
    user_id bigint DEFAULT 0 NOT NULL,
    method character varying(8),
    path character varying(255),
    body_hash character varying(64) NOT NULL,
    response_code integer,
    response_body text,
    expire_time timestamp without time zone NOT NULL,
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'saas_idempotency_record_pkey'
    ) THEN
        ALTER TABLE public.saas_idempotency_record ADD CONSTRAINT saas_idempotency_record_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_saas_idempotency_key
    ON public.saas_idempotency_record USING btree (tenant_id, user_id, idem_key) WHERE (deleted = 0);

COMMENT ON TABLE public.saas_idempotency_record IS '关键写接口幂等记录（Redis 24h 之外的 DB 兜底）';
COMMENT ON COLUMN public.saas_idempotency_record.idem_key IS '幂等键：请求头 X-Request-Id 或 Idempotency-Key';
COMMENT ON COLUMN public.saas_idempotency_record.user_id IS '发起请求的后台用户编号；匿名按 0';
COMMENT ON COLUMN public.saas_idempotency_record.method IS '请求方法（POST / PUT / DELETE）';
COMMENT ON COLUMN public.saas_idempotency_record.path IS '请求业务路径';
COMMENT ON COLUMN public.saas_idempotency_record.body_hash IS '请求体 SHA-256 哈希；同 key 不同哈希拒绝';
COMMENT ON COLUMN public.saas_idempotency_record.response_code IS '成功响应业务码（0）';
COMMENT ON COLUMN public.saas_idempotency_record.response_body IS '成功响应 JSON 原文（截断 256KB 内回放）';
COMMENT ON COLUMN public.saas_idempotency_record.expire_time IS '记录过期时间；过期后同 key 可重新写入';

-- -------------------- 5) ai_capability_config AI 能力配置 --------------------

CREATE TABLE IF NOT EXISTS public.ai_capability_config (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    capability character varying(16) NOT NULL,
    provider character varying(32),
    base_url character varying(255),
    api_key character varying(512),
    model character varying(96),
    timeout_ms integer DEFAULT 30000 NOT NULL,
    enabled boolean DEFAULT false NOT NULL,
    extra_json text,
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'ai_capability_config_pkey'
    ) THEN
        ALTER TABLE public.ai_capability_config ADD CONSTRAINT ai_capability_config_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_ai_capability_tenant
    ON public.ai_capability_config USING btree (tenant_id, capability) WHERE (deleted = 0);

COMMENT ON TABLE public.ai_capability_config IS 'AI 能力配置（llm 大模型 / asr 语音转写 / ocr 票据识别）';
COMMENT ON COLUMN public.ai_capability_config.capability IS '能力键：llm / asr / ocr';
COMMENT ON COLUMN public.ai_capability_config.provider IS '厂商 / 部署方式（llm: openai/ollama/custom；asr: sherpa_onnx/openai；ocr: rapidocr/vision_llm/openai）';
COMMENT ON COLUMN public.ai_capability_config.base_url IS '服务地址（http:// 或 https:// 开头）';
COMMENT ON COLUMN public.ai_capability_config.api_key IS '接口密钥；接口只返回末位掩码，绝不整串外发';
COMMENT ON COLUMN public.ai_capability_config.model IS '模型名（本地模型填启动时的完整模型标识）';
COMMENT ON COLUMN public.ai_capability_config.timeout_ms IS '调用超时毫秒（1000~120000）';
COMMENT ON COLUMN public.ai_capability_config.enabled IS '是否启用；未启用对应 AI 功能明确提示不可用';
COMMENT ON COLUMN public.ai_capability_config.extra_json IS '附加配置 JSON（llm 可填 inputPricePer1k / outputPricePer1k 单价，元/千 token）';
COMMENT ON COLUMN public.ai_capability_config.remark IS '备注';
