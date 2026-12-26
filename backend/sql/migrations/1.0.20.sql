-- v1.0.20 接待复盘 / 销售提成 / 票据 OCR 辅助入账
-- 表数量 233 -> 238；全部使用 IF NOT EXISTS，可重复执行。

CREATE TABLE IF NOT EXISTS public.crm_reception_review (
    id bigint NOT NULL,
    reception_id bigint NOT NULL,
    outcome integer DEFAULT 0 NOT NULL,
    reason character varying(500),
    competitor character varying(255),
    summary character varying(1000),
    improvement character varying(1000),
    next_task character varying(500),
    next_task_due timestamp without time zone,
    task_status integer DEFAULT 0 NOT NULL,
    completed_time timestamp without time zone,
    owner_user_id bigint,
    dept_id bigint,
    remark character varying(500),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL
);
DO $$ BEGIN IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'crm_reception_review_pkey') THEN ALTER TABLE public.crm_reception_review ADD CONSTRAINT crm_reception_review_pkey PRIMARY KEY (id); END IF; END $$;
CREATE UNIQUE INDEX IF NOT EXISTS uk_crm_reception_review_reception ON public.crm_reception_review USING btree (tenant_id, reception_id) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_crm_reception_review_dept ON public.crm_reception_review USING btree (tenant_id, dept_id, task_status);
COMMENT ON TABLE public.crm_reception_review IS '接待复盘记录与跟进任务';
COMMENT ON COLUMN public.crm_reception_review.outcome IS '0未成单 1成单';
COMMENT ON COLUMN public.crm_reception_review.task_status IS '0待执行 1已完成';

CREATE TABLE IF NOT EXISTS public.sal_commission_rule (
    id bigint NOT NULL,
    name character varying(100) NOT NULL,
    biz_type integer DEFAULT 1 NOT NULL,
    rate numeric(7,2) DEFAULT 0 NOT NULL,
    min_amount numeric(14,2),
    max_amount numeric(14,2),
    status integer DEFAULT 1 NOT NULL,
    dept_id bigint,
    remark character varying(500),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL
);
DO $$ BEGIN IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'sal_commission_rule_pkey') THEN ALTER TABLE public.sal_commission_rule ADD CONSTRAINT sal_commission_rule_pkey PRIMARY KEY (id); END IF; END $$;
CREATE INDEX IF NOT EXISTS idx_sal_commission_rule_dept ON public.sal_commission_rule USING btree (tenant_id, dept_id, status);
COMMENT ON TABLE public.sal_commission_rule IS '销售提成规则';
COMMENT ON COLUMN public.sal_commission_rule.biz_type IS '1已签合同';
COMMENT ON COLUMN public.sal_commission_rule.rate IS '提成比例（百分比，5 表示 5%）';

CREATE TABLE IF NOT EXISTS public.sal_commission_settlement (
    id bigint NOT NULL,
    batch_no character varying(40) NOT NULL,
    rule_id bigint,
    rule_name character varying(100),
    period_start timestamp without time zone,
    period_end timestamp without time zone,
    item_count integer DEFAULT 0 NOT NULL,
    total_base numeric(14,2) DEFAULT 0 NOT NULL,
    total_commission numeric(14,2) DEFAULT 0 NOT NULL,
    status integer DEFAULT 0 NOT NULL,
    confirmed_time timestamp without time zone,
    confirmed_by bigint,
    dept_id bigint,
    remark character varying(500),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL
);
DO $$ BEGIN IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'sal_commission_settlement_pkey') THEN ALTER TABLE public.sal_commission_settlement ADD CONSTRAINT sal_commission_settlement_pkey PRIMARY KEY (id); END IF; END $$;
CREATE INDEX IF NOT EXISTS idx_sal_commission_settlement_dept ON public.sal_commission_settlement USING btree (tenant_id, dept_id, status);
COMMENT ON TABLE public.sal_commission_settlement IS '销售提成结算批次';
COMMENT ON COLUMN public.sal_commission_settlement.status IS '0草稿 1已确认';

CREATE TABLE IF NOT EXISTS public.sal_commission_item (
    id bigint NOT NULL,
    settlement_id bigint NOT NULL,
    biz_type integer DEFAULT 1 NOT NULL,
    biz_id bigint,
    biz_no character varying(64),
    customer_id bigint,
    customer_name character varying(128),
    base_amount numeric(14,2) DEFAULT 0 NOT NULL,
    rate numeric(7,2) DEFAULT 0 NOT NULL,
    commission_amount numeric(14,2) DEFAULT 0 NOT NULL,
    owner_user_id bigint,
    biz_time timestamp without time zone,
    dept_id bigint,
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL
);
DO $$ BEGIN IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'sal_commission_item_pkey') THEN ALTER TABLE public.sal_commission_item ADD CONSTRAINT sal_commission_item_pkey PRIMARY KEY (id); END IF; END $$;
CREATE INDEX IF NOT EXISTS idx_sal_commission_item_settlement ON public.sal_commission_item USING btree (tenant_id, settlement_id);
COMMENT ON TABLE public.sal_commission_item IS '销售提成结算明细';

CREATE TABLE IF NOT EXISTS public.fin_ocr_record (
    id bigint NOT NULL,
    source_type integer DEFAULT 1 NOT NULL,
    file_url character varying(500),
    provider character varying(32),
    ocr_text text,
    extracted_json text,
    total_amount numeric(14,2),
    tax_amount numeric(14,2),
    invoice_no character varying(64),
    biz_type integer DEFAULT 2 NOT NULL,
    ocr_status integer DEFAULT 0 NOT NULL,
    confirm_status integer DEFAULT 0 NOT NULL,
    voucher_id bigint,
    error_msg character varying(500),
    dept_id bigint,
    remark character varying(500),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL
);
DO $$ BEGIN IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fin_ocr_record_pkey') THEN ALTER TABLE public.fin_ocr_record ADD CONSTRAINT fin_ocr_record_pkey PRIMARY KEY (id); END IF; END $$;
CREATE INDEX IF NOT EXISTS idx_fin_ocr_record_dept ON public.fin_ocr_record USING btree (tenant_id, dept_id, confirm_status);
COMMENT ON TABLE public.fin_ocr_record IS '票据 OCR 识别记录与人工确认入账';
COMMENT ON COLUMN public.fin_ocr_record.ocr_status IS '0待识别 1已识别 2识别失败待人工录入';
COMMENT ON COLUMN public.fin_ocr_record.confirm_status IS '0待确认 1已入账 2已作废';

-- 菜单：财务管理下新增「提成与票据」(id 905200)，复用 finance 权限
INSERT INTO public.system_menu
    (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
     status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
SELECT 905200, '提成与票据', 'saas:finance:voucher:query', 2, 8,
    COALESCE((SELECT id FROM public.system_menu WHERE name = '财务管理' AND type = 1 AND deleted = 0 ORDER BY id LIMIT 1), 1894),
    'commission-ocr', 'ep:document-add', 'saas/finance/commissionOcr/index', 'SaasFinanceCommissionOcr',
    0, true, true, true, '1', now(), '1', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.system_menu WHERE id = 905200);
INSERT INTO public.system_role_menu
    (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT v.id, v.role_id, 905200, '1', now(), '1', now(), 0, 0
FROM (VALUES (995200, 1), (995201, 2)) AS v(id, role_id)
WHERE NOT EXISTS (SELECT 1 FROM public.system_role_menu rm WHERE rm.role_id = v.role_id AND rm.menu_id = 905200);
UPDATE public.system_menu SET deleted = 0, visible = true, update_time = now() WHERE id = 905200 AND deleted = 1;
