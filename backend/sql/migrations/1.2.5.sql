-- v1.2.5 通用能力补齐（全部幂等，可重复执行）
-- 1) 客户：丢单原因字段 + 跟进记录表 crm_follow_record
-- 2) 财务：应收台账 fin_receivable_plan（定金/进度/尾款节点 + 账龄）
-- 3) 项目：变更单 prj_change_order（增/减项/换品牌 + 客户确认）
-- 4) 售后：工单挂产品/SN/设备型号/安装位置/保修截止日/二次上门标记
-- 5) 菜单与超管授权：变更单（900650 起）、应收台账（901520 起）
-- 不含任何客户/伙伴身份数据；新表统一 tenant_id + 逻辑删除。

-- -------------------- 1) 客户丢单原因 + 跟进记录 --------------------

ALTER TABLE public.crm_customer ADD COLUMN IF NOT EXISTS lost_reason character varying(64);
ALTER TABLE public.crm_customer ADD COLUMN IF NOT EXISTS lost_note character varying(500);
ALTER TABLE public.crm_customer ADD COLUMN IF NOT EXISTS lost_time timestamp without time zone;
COMMENT ON COLUMN public.crm_customer.lost_reason IS '丢单/流失原因（通用枚举：price 价格 / competitor 竞品 / budget 预算 / delay 拖延 / no_need 无需求 / other 其他）';
COMMENT ON COLUMN public.crm_customer.lost_note IS '丢单补充说明';
COMMENT ON COLUMN public.crm_customer.lost_time IS '标记流失时间';

CREATE TABLE IF NOT EXISTS public.crm_follow_record (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    dept_id bigint,
    customer_id bigint NOT NULL,
    reception_id bigint,
    follow_type character varying(16) DEFAULT 'phone'::character varying NOT NULL,
    content text NOT NULL,
    next_follow_time timestamp without time zone,
    owner_id bigint,
    creator character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0 NOT NULL
);
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'crm_follow_record_pkey') THEN
        ALTER TABLE public.crm_follow_record ADD CONSTRAINT crm_follow_record_pkey PRIMARY KEY (id);
    END IF;
END $$;
CREATE INDEX IF NOT EXISTS idx_crm_follow_record_customer
    ON public.crm_follow_record USING btree (tenant_id, customer_id, deleted);
CREATE INDEX IF NOT EXISTS idx_crm_follow_record_next
    ON public.crm_follow_record USING btree (tenant_id, next_follow_time, deleted);
COMMENT ON TABLE public.crm_follow_record IS '客户跟进记录（每次沟通留痕，可回填客户最近/下次跟进时间）';
COMMENT ON COLUMN public.crm_follow_record.customer_id IS '客户 crm_customer.id';
COMMENT ON COLUMN public.crm_follow_record.reception_id IS '关联接待 crm_reception.id（可空）';
COMMENT ON COLUMN public.crm_follow_record.follow_type IS '跟进方式：phone 电话 / wechat 微信 / visit 到店/上门 / other 其他';
COMMENT ON COLUMN public.crm_follow_record.content IS '跟进内容';
COMMENT ON COLUMN public.crm_follow_record.next_follow_time IS '下次跟进时间（超期未跟进提醒依据）';
COMMENT ON COLUMN public.crm_follow_record.owner_id IS '跟进人（默认当前登录人）';

-- -------------------- 2) 应收台账 --------------------

CREATE TABLE IF NOT EXISTS public.fin_receivable_plan (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    dept_id bigint,
    customer_id bigint,
    project_id bigint,
    contract_id bigint,
    stage character varying(16) DEFAULT 'other'::character varying NOT NULL,
    plan_name character varying(128) NOT NULL,
    amount numeric(12,2) NOT NULL DEFAULT 0,
    received_amount numeric(12,2) NOT NULL DEFAULT 0,
    due_date date,
    receive_time timestamp without time zone,
    status smallint NOT NULL DEFAULT 1,
    remark character varying(500),
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0 NOT NULL
);
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fin_receivable_plan_pkey') THEN
        ALTER TABLE public.fin_receivable_plan ADD CONSTRAINT fin_receivable_plan_pkey PRIMARY KEY (id);
    END IF;
END $$;
CREATE INDEX IF NOT EXISTS idx_fin_receivable_plan_project
    ON public.fin_receivable_plan USING btree (tenant_id, project_id, deleted);
CREATE INDEX IF NOT EXISTS idx_fin_receivable_plan_due
    ON public.fin_receivable_plan USING btree (tenant_id, status, due_date, deleted);
COMMENT ON TABLE public.fin_receivable_plan IS '应收台账（合同/项目收款节点计划：定金/进度款/尾款，支持收款登记与账龄）';
COMMENT ON COLUMN public.fin_receivable_plan.stage IS '收款节点：deposit 定金 / progress 进度款 / final 尾款 / other 其他';
COMMENT ON COLUMN public.fin_receivable_plan.plan_name IS '应收节点名称';
COMMENT ON COLUMN public.fin_receivable_plan.amount IS '应收金额';
COMMENT ON COLUMN public.fin_receivable_plan.received_amount IS '已收金额';
COMMENT ON COLUMN public.fin_receivable_plan.due_date IS '应收日期（账龄与逾期计算基准）';
COMMENT ON COLUMN public.fin_receivable_plan.status IS '状态：1 待收 2 部分收款 3 已收清 4 已取消';

-- -------------------- 3) 项目变更单 --------------------

CREATE TABLE IF NOT EXISTS public.prj_change_order (
    id bigint NOT NULL,
    tenant_id bigint NOT NULL,
    dept_id bigint,
    project_id bigint NOT NULL,
    change_no character varying(32),
    title character varying(128) NOT NULL,
    change_type character varying(16) DEFAULT 'add'::character varying NOT NULL,
    amount numeric(12,2) NOT NULL DEFAULT 0,
    description text,
    items_json jsonb DEFAULT '[]'::jsonb,
    status smallint NOT NULL DEFAULT 1,
    confirm_remark character varying(500),
    confirm_time timestamp without time zone,
    creator character varying(64) DEFAULT ''::character varying,
    updater character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint DEFAULT 0 NOT NULL
);
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'prj_change_order_pkey') THEN
        ALTER TABLE public.prj_change_order ADD CONSTRAINT prj_change_order_pkey PRIMARY KEY (id);
    END IF;
END $$;
CREATE INDEX IF NOT EXISTS idx_prj_change_order_project
    ON public.prj_change_order USING btree (tenant_id, project_id, deleted);
COMMENT ON TABLE public.prj_change_order IS '项目变更单（增项/减项/换品牌/其他现场变更，带金额与客户确认留痕）';
COMMENT ON COLUMN public.prj_change_order.change_type IS '变更类型：add 增项 / reduce 减项 / brand 换品牌 / other 其他';
COMMENT ON COLUMN public.prj_change_order.amount IS '变更金额（增项为正，减项可为负）';
COMMENT ON COLUMN public.prj_change_order.items_json IS '变更明细 JSON 数组（name/oldModel/newModel/qty/amount/remark）';
COMMENT ON COLUMN public.prj_change_order.status IS '状态：1 草稿 2 待客户确认 3 已确认 4 已拒绝 5 已取消';

-- -------------------- 4) 售后工单挂设备/保修 --------------------

ALTER TABLE public.crm_aftersale ADD COLUMN IF NOT EXISTS product_id bigint;
ALTER TABLE public.crm_aftersale ADD COLUMN IF NOT EXISTS sn character varying(128);
ALTER TABLE public.crm_aftersale ADD COLUMN IF NOT EXISTS device_model character varying(128);
ALTER TABLE public.crm_aftersale ADD COLUMN IF NOT EXISTS install_location character varying(128);
ALTER TABLE public.crm_aftersale ADD COLUMN IF NOT EXISTS warranty_end_date date;
ALTER TABLE public.crm_aftersale ADD COLUMN IF NOT EXISTS is_second_visit boolean DEFAULT false NOT NULL;
COMMENT ON COLUMN public.crm_aftersale.product_id IS '涉及产品 prd_product.id（可空）';
COMMENT ON COLUMN public.crm_aftersale.sn IS '设备序列号/SN（可空）';
COMMENT ON COLUMN public.crm_aftersale.device_model IS '设备型号快照';
COMMENT ON COLUMN public.crm_aftersale.install_location IS '安装位置（房间/点位）';
COMMENT ON COLUMN public.crm_aftersale.warranty_end_date IS '保修截止日（到期前可提示；为空表示未知）';
COMMENT ON COLUMN public.crm_aftersale.is_second_visit IS '是否二次上门';

-- -------------------- 5) 菜单与超管授权（幂等） --------------------

-- 5.1 项目 → 变更单（父级 900500 项目管理）
INSERT INTO public.system_menu
    (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
     status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
SELECT 900650, '变更单', '', 2, 6, 900500, 'change-order', 'ep:edit',
    'saas/project/change-order/index', 'SaasProjectChangeOrder',
    0, true, true, true, '1', now(), '1', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.system_menu WHERE id = 900650);

INSERT INTO public.system_menu
    (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
     status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
SELECT v.id, v.name, v.permission, 3, v.sort, 900650, '', '', NULL, NULL,
    0, true, true, true, '1', now(), '1', now(), 0
FROM (VALUES
    (900651, '变更单查询', 'saas:project:change-order:query',  1),
    (900652, '变更单新建', 'saas:project:change-order:create', 2),
    (900653, '变更单修改', 'saas:project:change-order:update', 3),
    (900654, '变更单确认', 'saas:project:change-order:confirm', 4),
    (900655, '变更单作废', 'saas:project:change-order:cancel', 5),
    (900656, '变更单删除', 'saas:project:change-order:delete', 6)
) AS v(id, name, permission, sort)
WHERE NOT EXISTS (SELECT 1 FROM public.system_menu m WHERE m.id = v.id);

-- 5.2 财务管理 → 应收台账（父级 1894 财务管理）
INSERT INTO public.system_menu
    (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
     status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
SELECT 901520, '应收台账', '', 2, 30, 1894, 'receivable', 'ep:money',
    'fms/receivable/index', 'FmsReceivable',
    0, true, true, true, '1', now(), '1', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.system_menu WHERE id = 901520);

INSERT INTO public.system_menu
    (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
     status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
SELECT v.id, v.name, v.permission, 3, v.sort, 901520, '', '', NULL, NULL,
    0, true, true, true, '1', now(), '1', now(), 0
FROM (VALUES
    (901521, '应收查询', 'fms:receivable:query',   1),
    (901522, '应收新建', 'fms:receivable:create',  2),
    (901523, '应收修改', 'fms:receivable:update',  3),
    (901524, '收款登记', 'fms:receivable:receive', 4),
    (901525, '应收删除', 'fms:receivable:delete',  5),
    (901526, '应收作废', 'fms:receivable:cancel',  6)
) AS v(id, name, permission, sort)
WHERE NOT EXISTS (SELECT 1 FROM public.system_menu m WHERE m.id = v.id);

-- 5.3 超管角色（role_id=1）授权
INSERT INTO public.system_role_menu
    (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT 993650 + (v.menu_id - 900650), 1, v.menu_id, '1', now(), '1', now(), 0, 0
FROM (VALUES (900650), (900651), (900652), (900653), (900654), (900655), (900656)) AS v(menu_id)
WHERE NOT EXISTS (
    SELECT 1 FROM public.system_role_menu rm WHERE rm.role_id = 1 AND rm.menu_id = v.menu_id
);

INSERT INTO public.system_role_menu
    (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT 993520 + (v.menu_id - 901520), 1, v.menu_id, '1', now(), '1', now(), 0, 0
FROM (VALUES (901520), (901521), (901522), (901523), (901524), (901525), (901526)) AS v(menu_id)
WHERE NOT EXISTS (
    SELECT 1 FROM public.system_role_menu rm WHERE rm.role_id = 1 AND rm.menu_id = v.menu_id
);

-- 5.4 软删兜底：历史上被软删的同 id 菜单恢复可见
UPDATE public.system_menu SET deleted = 0, visible = true, update_time = now()
WHERE id IN (900650, 900651, 900652, 900653, 900654, 900655, 900656,
             901520, 901521, 901522, 901523, 901524, 901525, 901526) AND deleted = 1;
