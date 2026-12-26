-- =============================================================================
-- 1.0.11 增量迁移（幂等，可被 deploy/local/up.sh 用 psql -v ON_ERROR_STOP=1 重复执行）
--
-- 覆盖项：
--   1) 教务为可选板块：默认关闭并排到侧栏菜单底部（需要时可在「板块管理」重新开启）
--   仅首次升级（菜单 sort 仍为旧种子值 5）时把既有租户的板块开关置为关闭，
--   后续重复执行不会覆盖管理员手动开启的状态。
-- 表数量不变。
-- =============================================================================

DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM public.system_menu WHERE id = 904100 AND sort = 5) THEN
    UPDATE public.system_menu
       SET sort = 260, update_time = now()
     WHERE id = 904100;

    IF to_regclass('public.saas_module_setting') IS NOT NULL THEN
      UPDATE public.saas_module_setting
         SET enabled = false, sort = 260, update_time = now()
       WHERE module_code = 'edu' AND deleted = 0;
    END IF;
  END IF;
END $$;

UPDATE public.system_menu
   SET sort = 260, update_time = now()
 WHERE id = 904100 AND sort <> 260;
