-- =============================================================================
-- 1.0.13 增量迁移（幂等，可被 deploy/local/up.sh 用 psql -v ON_ERROR_STOP=1 重复执行）
--
-- 覆盖项：
--   1) plan_room.room_type varchar(32)：房间功能类型 key（living/dining/kitchen/bedroom/…）
--   2) plan_item.params_json jsonb：点位级专业参数（照度 / WiFi 参数覆盖）
--   3) plan_main.analysis_json jsonb：方案级分析元数据（circuits / dimensions 等）
--   4) prd_product 照明默认参数：light_flux_lm / power_w / beam_angle_deg / color_temp_k
-- 不新增表、不新增菜单与权限点；全部 ADD COLUMN IF NOT EXISTS，重复执行 0 错误。
-- =============================================================================

-- -------------------- 1) plan_room.room_type --------------------

DO $$
BEGIN
    IF to_regclass('public.plan_room') IS NOT NULL THEN
        ALTER TABLE public.plan_room ADD COLUMN IF NOT EXISTS room_type character varying(32);
        COMMENT ON COLUMN public.plan_room.room_type IS '房间功能类型 key：living/dining/kitchen/bedroom/bathroom/study/closet/balcony/corridor/office/meeting/reception/other；空表示未设置';
    END IF;
END $$;

-- -------------------- 2) plan_item.params_json --------------------

DO $$
BEGIN
    IF to_regclass('public.plan_item') IS NOT NULL THEN
        ALTER TABLE public.plan_item ADD COLUMN IF NOT EXISTS params_json jsonb;
        COMMENT ON COLUMN public.plan_item.params_json IS '点位级专业参数 JSON（照度/WiFi 参数覆盖）；必须走 JsonbTypeHandler，空对象 {} 表示清空参数覆盖';
    END IF;
END $$;

-- -------------------- 3) plan_main.analysis_json --------------------

DO $$
BEGIN
    IF to_regclass('public.plan_main') IS NOT NULL THEN
        ALTER TABLE public.plan_main ADD COLUMN IF NOT EXISTS analysis_json jsonb;
        COMMENT ON COLUMN public.plan_main.analysis_json IS '方案级分析元数据 JSON，如 {"circuits":{"<floorplanId>":[...]},"dimensions":{"<floorplanId>":[...]}}；必须走 JsonbTypeHandler';
    END IF;
END $$;

-- -------------------- 4) prd_product 照明默认参数 --------------------

DO $$
BEGIN
    IF to_regclass('public.prd_product') IS NOT NULL THEN
        ALTER TABLE public.prd_product ADD COLUMN IF NOT EXISTS light_flux_lm integer;
        ALTER TABLE public.prd_product ADD COLUMN IF NOT EXISTS power_w numeric(10,2);
        ALTER TABLE public.prd_product ADD COLUMN IF NOT EXISTS beam_angle_deg integer;
        ALTER TABLE public.prd_product ADD COLUMN IF NOT EXISTS color_temp_k integer;
        COMMENT ON COLUMN public.prd_product.light_flux_lm IS '灯具光通量（流明 lm），设计器照度模拟默认带入；空表示未配置';
        COMMENT ON COLUMN public.prd_product.power_w IS '灯具额定功率（W，两位小数）；空表示未配置';
        COMMENT ON COLUMN public.prd_product.beam_angle_deg IS '光束角（度），0-180；空表示未配置';
        COMMENT ON COLUMN public.prd_product.color_temp_k IS '色温（K）；空表示未配置';
    END IF;
END $$;
