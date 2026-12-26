-- v1.0.21 水电交底 / 调试 / 验收 / 交付资料包
-- 表数量 238 -> 239；IF NOT EXISTS 可重复执行。
CREATE TABLE IF NOT EXISTS public.prj_delivery_check (
    id bigint NOT NULL,
    project_id bigint,
    project_name character varying(128),
    phase integer DEFAULT 1 NOT NULL,
    title character varying(200) NOT NULL,
    checklist_json text,
    status integer DEFAULT 0 NOT NULL,
    owner_user_id bigint,
    due_date timestamp without time zone,
    completed_time timestamp without time zone,
    file_urls character varying(1000),
    result character varying(500),
    dept_id bigint,
    remark character varying(500),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL
);
DO $$ BEGIN IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'prj_delivery_check_pkey') THEN ALTER TABLE public.prj_delivery_check ADD CONSTRAINT prj_delivery_check_pkey PRIMARY KEY (id); END IF; END $$;
CREATE INDEX IF NOT EXISTS idx_prj_delivery_check_project ON public.prj_delivery_check USING btree (tenant_id, project_id, phase);
COMMENT ON TABLE public.prj_delivery_check IS '项目水电交底、调试、验收与交付资料清单';
COMMENT ON COLUMN public.prj_delivery_check.phase IS '1水电交底 2调试 3验收 4交付资料';
COMMENT ON COLUMN public.prj_delivery_check.checklist_json IS '检查项 JSON 数组 [{label,done}]';
COMMENT ON COLUMN public.prj_delivery_check.status IS '0待完成 1已完成';

INSERT INTO public.system_menu
    (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
     status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
SELECT 904200, '交付清单', 'saas:project:acceptance:query', 2, 9, 900500,
    'delivery', 'ep:finished', 'saas/project/delivery/index', 'SaasProjectDelivery',
    0, true, true, true, '1', now(), '1', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.system_menu WHERE id = 904200);
INSERT INTO public.system_role_menu
    (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT v.id, v.role_id, 904200, '1', now(), '1', now(), 0, 0
FROM (VALUES (994200, 1), (994201, 2)) AS v(id, role_id)
WHERE NOT EXISTS (SELECT 1 FROM public.system_role_menu rm WHERE rm.role_id = v.role_id AND rm.menu_id = 904200);
