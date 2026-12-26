-- v1.0.19 智能接待与客户旅程：接待登记 / 需求确认单 / 接待转写
-- 表数量 230 -> 233；全部使用 IF NOT EXISTS，可重复执行。

CREATE TABLE IF NOT EXISTS public.crm_reception (
    id bigint NOT NULL,
    reception_no character varying(32),
    customer_id bigint,
    customer_name character varying(64) NOT NULL,
    mobile character varying(32),
    source character varying(32),
    status integer DEFAULT 0 NOT NULL,
    budget_min numeric(12,2),
    budget_max numeric(12,2),
    house_type character varying(64),
    area_sqm numeric(10,2),
    decision_maker character varying(64),
    demand character varying(1000),
    priority integer DEFAULT 1 NOT NULL,
    owner_user_id bigint,
    dept_id bigint,
    next_action character varying(255),
    remark character varying(500),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'crm_reception_pkey') THEN
        ALTER TABLE public.crm_reception ADD CONSTRAINT crm_reception_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_crm_reception_tenant_status
    ON public.crm_reception USING btree (tenant_id, status, create_time DESC);
CREATE INDEX IF NOT EXISTS idx_crm_reception_customer
    ON public.crm_reception USING btree (tenant_id, customer_id);
CREATE INDEX IF NOT EXISTS idx_crm_reception_dept
    ON public.crm_reception USING btree (tenant_id, dept_id, owner_user_id);

COMMENT ON TABLE public.crm_reception IS '智能接待登记：到店/来电/线上接待与跟进状态';
COMMENT ON COLUMN public.crm_reception.status IS '0待跟进 1跟进中 2已转方案 3已成交 4已流失';

CREATE TABLE IF NOT EXISTS public.crm_requirement (
    id bigint NOT NULL,
    reception_id bigint NOT NULL,
    customer_id bigint,
    budget_min numeric(12,2),
    budget_max numeric(12,2),
    house_type character varying(64),
    rooms character varying(100),
    area_sqm numeric(10,2),
    style_pref character varying(100),
    smart_focus character varying(500),
    pain_points character varying(1000),
    decision_maker character varying(64),
    decision_role character varying(64),
    timeline character varying(100),
    must_have character varying(1000),
    exclude_items character varying(1000),
    confirm_status integer DEFAULT 0 NOT NULL,
    confirmed_time timestamp without time zone,
    confirmed_by bigint,
    remark character varying(500),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'crm_requirement_pkey') THEN
        ALTER TABLE public.crm_requirement ADD CONSTRAINT crm_requirement_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_crm_requirement_reception
    ON public.crm_requirement USING btree (tenant_id, reception_id) WHERE deleted = 0;

COMMENT ON TABLE public.crm_requirement IS '接待需求确认单：预算/户型/偏好/决策人与确认状态';
COMMENT ON COLUMN public.crm_requirement.confirm_status IS '0草稿 1已确认 2已作废';

CREATE TABLE IF NOT EXISTS public.crm_reception_transcript (
    id bigint NOT NULL,
    reception_id bigint NOT NULL,
    provider character varying(32),
    audio_name character varying(255),
    audio_url character varying(500),
    transcript text,
    edited_transcript text,
    summary character varying(1000),
    status integer DEFAULT 0 NOT NULL,
    error_msg character varying(500),
    duration_sec integer,
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'crm_reception_transcript_pkey') THEN
        ALTER TABLE public.crm_reception_transcript ADD CONSTRAINT crm_reception_transcript_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_crm_reception_transcript_reception
    ON public.crm_reception_transcript USING btree (tenant_id, reception_id, create_time DESC);

COMMENT ON TABLE public.crm_reception_transcript IS '接待语音转写：原始转写、人工校对稿与摘要';
COMMENT ON COLUMN public.crm_reception_transcript.status IS '0待校对 1已校对 2转写失败待手工录入';

-- 菜单：客户管理 -> 接待工作台（复用客户管理板块与基础权限，幂等）
INSERT INTO public.system_menu
    (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
     status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
SELECT 907200, '接待工作台', 'saas:customer:query', 2, 4, 900100, 'reception', 'ep:chat-dot-round',
    'saas/reception/index', 'SaasReception',
    0, true, true, true, '1', now(), '1', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.system_menu WHERE id = 907200);

INSERT INTO public.system_role_menu
    (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT v.id, v.role_id, 907200, '1', now(), '1', now(), 0, 0
FROM (VALUES (997200, 1), (997201, 2)) AS v(id, role_id)
WHERE NOT EXISTS (
    SELECT 1 FROM public.system_role_menu rm WHERE rm.role_id = v.role_id AND rm.menu_id = 907200
);

UPDATE public.system_menu SET deleted = 0, visible = true, update_time = now()
WHERE id = 907200 AND deleted = 1;
