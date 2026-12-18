-- 1.0.6 增量迁移（幂等，可重复执行）
-- 1) 板块联动规则表（验收通过 → 回访工单、严重告警 → 售后工单，默认关闭，开关在「系统管理 → 板块管理」）
-- 2) 不新增菜单：联动规则配置直接挂在已有的板块管理页（system_menu id=903000）下

CREATE TABLE IF NOT EXISTS public.saas_linkage_rule (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    rule_code character varying(64) NOT NULL,
    enabled boolean DEFAULT false NOT NULL,
    config_json text,
    trigger_count integer DEFAULT 0 NOT NULL,
    last_trigger_time timestamp without time zone,
    last_trigger_result character varying(255),
    last_trigger_ref character varying(64),
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'saas_linkage_rule_pkey'
    ) THEN
        ALTER TABLE public.saas_linkage_rule ADD CONSTRAINT saas_linkage_rule_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_saas_linkage_rule_tenant_code
    ON public.saas_linkage_rule USING btree (tenant_id, rule_code) WHERE (deleted = 0);
