-- v1.1.8 需求确认单 → 方案设计器草稿联动
-- 表数量不变（241）；全部使用 IF NOT EXISTS / 幂等守卫，可重复执行。
-- crm_requirement.plan_id 记录需求确认单生成的方案草稿；同一需求重复生成时复用。
ALTER TABLE public.crm_requirement ADD COLUMN IF NOT EXISTS plan_id bigint;
COMMENT ON COLUMN public.crm_requirement.plan_id IS '关联方案草稿 plan_main.id（需求确认后生成，可空；草稿被删除后可 force=true 重建并恢复）';
CREATE INDEX IF NOT EXISTS idx_crm_requirement_plan
    ON public.crm_requirement USING btree (tenant_id, plan_id)
    WHERE plan_id IS NOT NULL;

-- 方案说明需要完整承载需求确认单已确认的风格偏好 / 智能重点 / 痛点 / 必备项 / 预算 / 时间计划等，
-- 避免 500 字符截断；text 无长度限制，既有查询与接口字段类型不变。
DO $$
BEGIN
    IF to_regclass('public.plan_main') IS NOT NULL THEN
        ALTER TABLE public.plan_main ALTER COLUMN description TYPE text;
    END IF;
END $$;
