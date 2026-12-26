-- 1.0.4 增量迁移（幂等，可重复执行）
-- 1) 板块开关表
-- 2) 清掉历史遗留的可见菜单：后端没有对应模块，点进去只会空白/报错

CREATE TABLE IF NOT EXISTS public.saas_module_setting (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    module_code character varying(64) NOT NULL,
    enabled boolean DEFAULT true NOT NULL,
    sort integer,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updater character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'saas_module_setting_pkey'
    ) THEN
        ALTER TABLE public.saas_module_setting ADD CONSTRAINT saas_module_setting_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_saas_module_setting_tenant_code
    ON public.saas_module_setting USING btree (tenant_id, module_code) WHERE (deleted = 0);

-- 商城模块的后端已从本项目移除，菜单却还是 visible=true：留着就是死页面
UPDATE public.system_menu SET visible = false, update_time = CURRENT_TIMESTAMP
WHERE path = '/mall' AND parent_id = 0 AND visible = true;
