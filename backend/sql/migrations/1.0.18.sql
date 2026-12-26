-- =============================================================================
-- 1.0.18 增量迁移（幂等，可被 deploy/local/up.sh 用 psql -v ON_ERROR_STOP=1 重复执行）
--
-- 覆盖项：
--   1) prd_product 增 series_id / pinyin / pinyin_abbr
--   2) prd_series 产品系列
--   3) prd_product_spec 结构化规格参数行
--   4) prd_product_bundle_item 套餐组合明细
--   5) prd_price_change_log 批量改价审计
-- 表数量 226 -> 230；全部 ADD COLUMN IF NOT EXISTS / CREATE TABLE IF NOT EXISTS。
-- =============================================================================

ALTER TABLE public.prd_product ADD COLUMN IF NOT EXISTS series_id bigint;
ALTER TABLE public.prd_product ADD COLUMN IF NOT EXISTS pinyin character varying(128);
ALTER TABLE public.prd_product ADD COLUMN IF NOT EXISTS pinyin_abbr character varying(64);

CREATE INDEX IF NOT EXISTS idx_prd_product_series
    ON public.prd_product USING btree (tenant_id, series_id) WHERE (deleted = 0);
CREATE INDEX IF NOT EXISTS idx_prd_product_pinyin
    ON public.prd_product USING btree (tenant_id, pinyin) WHERE (deleted = 0);
CREATE INDEX IF NOT EXISTS idx_prd_product_pinyin_abbr
    ON public.prd_product USING btree (tenant_id, pinyin_abbr) WHERE (deleted = 0);

COMMENT ON COLUMN public.prd_product.series_id IS '所属产品系列 prd_series.id；空表示未归类';
COMMENT ON COLUMN public.prd_product.pinyin IS '名称全拼（小写，无空格），用于拼音检索';
COMMENT ON COLUMN public.prd_product.pinyin_abbr IS '名称拼音首字母（小写），用于首字母检索';

-- -------------------- 产品系列 --------------------

CREATE TABLE IF NOT EXISTS public.prd_series (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    parent_id bigint DEFAULT 0 NOT NULL,
    name character varying(64) NOT NULL,
    sort integer DEFAULT 0 NOT NULL,
    status smallint DEFAULT 0 NOT NULL,
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'prd_series_pkey') THEN
        ALTER TABLE public.prd_series ADD CONSTRAINT prd_series_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_prd_series_parent
    ON public.prd_series USING btree (tenant_id, parent_id) WHERE (deleted = 0);

COMMENT ON TABLE public.prd_series IS '产品系列（支持父子级，用于按系列选品与归并）';
COMMENT ON COLUMN public.prd_series.status IS '0 启用 1 停用';

-- -------------------- 结构化规格参数行 --------------------

CREATE TABLE IF NOT EXISTS public.prd_product_spec (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    product_id bigint NOT NULL,
    spec_name character varying(64) NOT NULL,
    spec_value character varying(255),
    unit character varying(16),
    sort integer DEFAULT 0 NOT NULL,
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'prd_product_spec_pkey') THEN
        ALTER TABLE public.prd_product_spec ADD CONSTRAINT prd_product_spec_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_prd_product_spec_item
    ON public.prd_product_spec USING btree (tenant_id, product_id, spec_name)
    WHERE (deleted = 0);

COMMENT ON TABLE public.prd_product_spec IS '产品结构化规格参数行（按产品维护，保存时整表替换）';

-- -------------------- 套餐组合明细 --------------------

CREATE TABLE IF NOT EXISTS public.prd_product_bundle_item (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    package_product_id bigint NOT NULL,
    item_product_id bigint NOT NULL,
    quantity numeric(12,2) DEFAULT 1 NOT NULL,
    discount_rate numeric(5,2) DEFAULT 100 NOT NULL,
    sort integer DEFAULT 0 NOT NULL,
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'prd_product_bundle_item_pkey') THEN
        ALTER TABLE public.prd_product_bundle_item ADD CONSTRAINT prd_product_bundle_item_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_prd_product_bundle_item
    ON public.prd_product_bundle_item USING btree (tenant_id, package_product_id, item_product_id)
    WHERE (deleted = 0);

COMMENT ON TABLE public.prd_product_bundle_item IS '套餐产品明细：子品 + 数量 + 折扣率（100=原价）';
COMMENT ON COLUMN public.prd_product_bundle_item.discount_rate IS '子品折扣率百分比（100 表示原价，0.01~100）';

-- -------------------- 批量改价审计 --------------------

CREATE TABLE IF NOT EXISTS public.prd_price_change_log (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    batch_id character varying(64) NOT NULL,
    product_id bigint NOT NULL,
    product_name character varying(128),
    price_field character varying(32) NOT NULL,
    old_value numeric(12,2),
    new_value numeric(12,2),
    adjust_mode character varying(16),
    adjust_value numeric(12,2),
    operator character varying(64) DEFAULT ''::character varying,
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'prd_price_change_log_pkey') THEN
        ALTER TABLE public.prd_price_change_log ADD CONSTRAINT prd_price_change_log_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_prd_price_change_log_product
    ON public.prd_price_change_log USING btree (tenant_id, product_id, create_time DESC);
CREATE INDEX IF NOT EXISTS idx_prd_price_change_log_batch
    ON public.prd_price_change_log USING btree (tenant_id, batch_id);

COMMENT ON TABLE public.prd_price_change_log IS '产品批量改价审计：每产品每字段一行前后值';