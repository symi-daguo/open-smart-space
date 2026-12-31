-- v1.2.0 方案页「AI 生成（调 A）」对接位（B-1）
-- 表数量不变（241）；全部使用 IF NOT EXISTS / 幂等守卫，可重复执行。
-- 只保存 A 侧返回的不透明方案 id、封面图链接与同步时间；不写回 A 库，不做双向同步。
ALTER TABLE public.plan_main ADD COLUMN IF NOT EXISTS ai_ext_plan_id character varying(64);
ALTER TABLE public.plan_main ADD COLUMN IF NOT EXISTS ai_cover_url character varying(1024);
ALTER TABLE public.plan_main ADD COLUMN IF NOT EXISTS ai_synced_at timestamp without time zone;
COMMENT ON COLUMN public.plan_main.ai_ext_plan_id IS 'A 侧（智能家居 AI 工作台）生成的方案 id（不透明字符串，跨端不解析；为空表示未对接）';
COMMENT ON COLUMN public.plan_main.ai_cover_url IS 'A 侧方案封面图链接（尽力从 A 方案详情读取；为空表示未返回）';
COMMENT ON COLUMN public.plan_main.ai_synced_at IS '最近一次与 A 侧 AI 方案对接同步的时间';
