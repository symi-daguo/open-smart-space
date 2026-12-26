-- v1.0.22 获客活动与经营地图
-- 表数量 239 -> 240；IF NOT EXISTS 可重复执行。
CREATE TABLE IF NOT EXISTS public.mkt_campaign (
    id bigint NOT NULL,
    dept_id bigint,
    name character varying(200) NOT NULL,
    channel character varying(64),
    status integer DEFAULT 0 NOT NULL,
    budget numeric(12,2) DEFAULT 0,
    start_date date,
    end_date date,
    lead_count integer DEFAULT 0 NOT NULL,
    remark character varying(500),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL
);
DO $$ BEGIN IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'mkt_campaign_pkey') THEN ALTER TABLE public.mkt_campaign ADD CONSTRAINT mkt_campaign_pkey PRIMARY KEY (id); END IF; END $$;
CREATE INDEX IF NOT EXISTS idx_mkt_campaign_dept ON public.mkt_campaign USING btree (tenant_id, dept_id, status);
COMMENT ON TABLE public.mkt_campaign IS '获客活动';
COMMENT ON COLUMN public.mkt_campaign.status IS '0草稿 1进行中 2已结束';
COMMENT ON COLUMN public.mkt_campaign.lead_count IS '累计线索数';

INSERT INTO public.system_menu
    (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
     status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
SELECT 900350, '获客活动', 'saas:customer:campaign:query', 2, 10, 900100,
    'campaigns', 'ep:promotion', 'saas/customer/campaign/index', 'SaasCustomerCampaign',
    0, true, true, true, '1', now(), '1', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.system_menu WHERE id = 900350);
INSERT INTO public.system_menu
    (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
     status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
SELECT 900351, '获客活动修改', 'saas:customer:campaign:update', 3, 1, 900350,
    '', '', '', '', 0, true, true, true, '1', now(), '1', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.system_menu WHERE id = 900351);
INSERT INTO public.system_menu
    (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
     status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
SELECT 900352, '获客活动删除', 'saas:customer:campaign:delete', 3, 2, 900350,
    '', '', '', '', 0, true, true, true, '1', now(), '1', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.system_menu WHERE id = 900352);
INSERT INTO public.system_role_menu
    (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT v.id, v.role_id, v.menu_id, '1', now(), '1', now(), 0, 0
FROM (VALUES (995300, 1, 900350), (995301, 2, 900350), (995302, 1, 900351), (995303, 2, 900351), (995304, 1, 900352), (995305, 2, 900352)) AS v(id, role_id, menu_id)
WHERE NOT EXISTS (SELECT 1 FROM public.system_role_menu rm WHERE rm.role_id = v.role_id AND rm.menu_id = v.menu_id);
