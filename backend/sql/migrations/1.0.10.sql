-- =============================================================================
-- 1.0.10 增量迁移（幂等，可被 deploy/local/up.sh 用 psql -v ON_ERROR_STOP=1 重复执行）
--
-- 覆盖项：
--   1) 新增 plan_share_receipt：客户分享页回执（确认方案 / 有疑问 / 想调整方案 / 预约沟通）
--      —— 补齐「方案工作台 → 分享页回执」闭环与 C3 方案确认率数据源（见 docs/modules.md 1.0.10）
-- 表数量 217 → 218；不新增菜单 / 按钮，沿用 saas:plan:query 与 saas:plan:update 权限
-- =============================================================================

CREATE TABLE IF NOT EXISTS public.plan_share_receipt (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    share_id bigint NOT NULL,
    plan_id bigint NOT NULL,
    receipt_type smallint NOT NULL,
    content character varying(500),
    contact_name character varying(60),
    contact_phone character varying(30),
    status smallint DEFAULT 0 NOT NULL,
    handle_remark character varying(255),
    handle_time timestamp without time zone,
    handler_id bigint,
    submit_ip character varying(64),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'plan_share_receipt_pkey'
    ) THEN
        ALTER TABLE public.plan_share_receipt ADD CONSTRAINT plan_share_receipt_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_plan_share_receipt_share
    ON public.plan_share_receipt USING btree (tenant_id, share_id) WHERE (deleted = 0);

CREATE INDEX IF NOT EXISTS idx_plan_share_receipt_plan
    ON public.plan_share_receipt USING btree (tenant_id, plan_id) WHERE (deleted = 0);

COMMENT ON TABLE public.plan_share_receipt IS '方案分享页客户回执（确认方案 / 有疑问 / 想调整方案 / 预约沟通）';
COMMENT ON COLUMN public.plan_share_receipt.share_id IS '所属分享记录 plan_share.id';
COMMENT ON COLUMN public.plan_share_receipt.plan_id IS '所属方案 plan_main.id（冗余，便于按方案汇总）';
COMMENT ON COLUMN public.plan_share_receipt.receipt_type IS '1=确认方案 2=有疑问 3=想调整方案 4=预约沟通';
COMMENT ON COLUMN public.plan_share_receipt.status IS '0=待处理 1=已处理';
COMMENT ON COLUMN public.plan_share_receipt.handle_remark IS '销售处理备注';
COMMENT ON COLUMN public.plan_share_receipt.submit_ip IS '提交来源 IP（仅内部审计，不对外返回）';