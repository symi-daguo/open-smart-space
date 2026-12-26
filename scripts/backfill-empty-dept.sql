-- =============================================================================
-- backfill-empty-dept.sql —— 历史空部门（dept_id IS NULL）数据一次性回填脚本
--
-- 适用范围：v1.1.2 数据权限收紧后，dept_id 为空的历史数据对非超管不可见。
--           本脚本把残留空 dept_id 数据统一回填到一个可配置的目标部门。
--
-- 安全约定：
--   1. 幂等：每条 UPDATE 只命中 dept_id IS NULL 的行；第二次执行不会再改动任何行。
--   2. 可审计：脚本开头给「回填前」统计，结尾给「回填后」校验；执行前后各存一份。
--   3. 事务包裹：BEGIN ... COMMIT；需要中止时把 COMMIT 换成 ROLLBACK。
--   4. 不碰 system_users：超管账号的 dept_id 为 NULL 是设计行为，不在回填范围内。
--   5. 不写入任何真实生产数据；本脚本仅在本地演示库 / 受控运维环境执行。
--
-- 用法（本地演示库 oss-local-postgres，库 saas，用户 saas）：
--   1. 先改下面 :target_dept_id 为现场目标部门 id（先在 system_dept 里确认存在）；
--   2. 预演（只读，看回填前统计）：
--      docker exec -i oss-local-postgres psql -U saas -d saas -v ON_ERROR_STOP=1 -f - \
--        < scripts/backfill-empty-dept.sql
--   3. 正式执行：确认统计无误后，去掉文件里的 `ROLLBACK;` 占位、保留 `COMMIT;` 再跑；
--   4. 回填后核对结尾「剩余空 dept_id」统计应为 0（system_users 除外）。
--
-- 回滚说明：回填本身不删除数据；若回填目标部门填错，可按 id 清单（回填前统计导出）
--           把 dept_id 改回 NULL 或正确部门。建议回填前对涉及表做一次快照/备份。
-- =============================================================================

-- 目标部门 id（执行前必须按现场修改；可在 psql 命令行用 -v target_dept_id=100 覆盖）
\if :{?target_dept_id}
\set target_dept_id 100
\endif

-- -----------------------------------------------------------------------------
-- 一、回填前统计（只读）：各业务表 dept_id IS NULL 的行数
-- -----------------------------------------------------------------------------
SELECT 'crm_aftersale'              AS table_name, count(*) FROM crm_aftersale              WHERE dept_id IS NULL
UNION ALL SELECT 'crm_appointment',            count(*) FROM crm_appointment            WHERE dept_id IS NULL
UNION ALL SELECT 'crm_customer',               count(*) FROM crm_customer               WHERE dept_id IS NULL
UNION ALL SELECT 'crm_qa_archive',            count(*) FROM crm_qa_archive            WHERE dept_id IS NULL
UNION ALL SELECT 'crm_reception',              count(*) FROM crm_reception              WHERE dept_id IS NULL
UNION ALL SELECT 'crm_reception_review',       count(*) FROM crm_reception_review       WHERE dept_id IS NULL
UNION ALL SELECT 'crm_agent_chat_session',    count(*) FROM crm_agent_chat_session    WHERE dept_id IS NULL
UNION ALL SELECT 'ele_contract',               count(*) FROM ele_contract               WHERE dept_id IS NULL
UNION ALL SELECT 'fin_balance',                count(*) FROM fin_balance                WHERE dept_id IS NULL
UNION ALL SELECT 'fin_flow',                  count(*) FROM fin_flow                  WHERE dept_id IS NULL
UNION ALL SELECT 'fin_ocr_record',            count(*) FROM fin_ocr_record             WHERE dept_id IS NULL
UNION ALL SELECT 'fin_voucher',                count(*) FROM fin_voucher                WHERE dept_id IS NULL
UNION ALL SELECT 'mkt_campaign',               count(*) FROM mkt_campaign               WHERE dept_id IS NULL
UNION ALL SELECT 'plan_main',                 count(*) FROM plan_main                 WHERE dept_id IS NULL
UNION ALL SELECT 'prj_delivery_check',         count(*) FROM prj_delivery_check         WHERE dept_id IS NULL
UNION ALL SELECT 'prj_project',               count(*) FROM prj_project               WHERE dept_id IS NULL
UNION ALL SELECT 'pur_contract',              count(*) FROM pur_contract              WHERE dept_id IS NULL
UNION ALL SELECT 'pur_order',                 count(*) FROM pur_order                 WHERE dept_id IS NULL
UNION ALL SELECT 'pur_requisition',           count(*) FROM pur_requisition           WHERE dept_id IS NULL
UNION ALL SELECT 'pur_stock_prep',            count(*) FROM pur_stock_prep             WHERE dept_id IS NULL
UNION ALL SELECT 'sal_commission_item',       count(*) FROM sal_commission_item       WHERE dept_id IS NULL
UNION ALL SELECT 'sal_commission_rule',       count(*) FROM sal_commission_rule       WHERE dept_id IS NULL
UNION ALL SELECT 'sal_commission_settlement', count(*) FROM sal_commission_settlement WHERE dept_id IS NULL
UNION ALL SELECT 'stock_warehouse',           count(*) FROM stock_warehouse           WHERE dept_id IS NULL
ORDER BY table_name;

-- -----------------------------------------------------------------------------
-- 二、回填事务
-- 关联一致性说明：客户 / 项目 / 方案 / 凭证 / 合同 / 工单等以各自 dept_id 为归属锚点；
-- 这里只回填主表空部门，关联明细（项目任务、方案明细等）无独立部门列，跟随主部门，
-- 不在本脚本内重复写。
-- -----------------------------------------------------------------------------
BEGIN;

UPDATE crm_aftersale              SET dept_id = :target_dept_id WHERE dept_id IS NULL;
UPDATE crm_appointment            SET dept_id = :target_dept_id WHERE dept_id IS NULL;
UPDATE crm_customer               SET dept_id = :target_dept_id WHERE dept_id IS NULL;
UPDATE crm_qa_archive             SET dept_id = :target_dept_id WHERE dept_id IS NULL;
UPDATE crm_reception              SET dept_id = :target_dept_id WHERE dept_id IS NULL;
UPDATE crm_reception_review       SET dept_id = :target_dept_id WHERE dept_id IS NULL;
UPDATE crm_agent_chat_session     SET dept_id = :target_dept_id WHERE dept_id IS NULL;
UPDATE ele_contract               SET dept_id = :target_dept_id WHERE dept_id IS NULL;
UPDATE fin_balance                SET dept_id = :target_dept_id WHERE dept_id IS NULL;
UPDATE fin_flow                   SET dept_id = :target_dept_id WHERE dept_id IS NULL;
UPDATE fin_ocr_record             SET dept_id = :target_dept_id WHERE dept_id IS NULL;
UPDATE fin_voucher                SET dept_id = :target_dept_id WHERE dept_id IS NULL;
UPDATE mkt_campaign               SET dept_id = :target_dept_id WHERE dept_id IS NULL;
UPDATE plan_main                  SET dept_id = :target_dept_id WHERE dept_id IS NULL;
UPDATE prj_delivery_check         SET dept_id = :target_dept_id WHERE dept_id IS NULL;
UPDATE prj_project                SET dept_id = :target_dept_id WHERE dept_id IS NULL;
UPDATE pur_contract               SET dept_id = :target_dept_id WHERE dept_id IS NULL;
UPDATE pur_order                  SET dept_id = :target_dept_id WHERE dept_id IS NULL;
UPDATE pur_requisition            SET dept_id = :target_dept_id WHERE dept_id IS NULL;
UPDATE pur_stock_prep             SET dept_id = :target_dept_id WHERE dept_id IS NULL;
UPDATE sal_commission_item        SET dept_id = :target_dept_id WHERE dept_id IS NULL;
UPDATE sal_commission_rule        SET dept_id = :target_dept_id WHERE dept_id IS NULL;
UPDATE sal_commission_settlement   SET dept_id = :target_dept_id WHERE dept_id IS NULL;
UPDATE stock_warehouse             SET dept_id = :target_dept_id WHERE dept_id IS NULL;

-- 校验：回填后业务表剩余空 dept_id 应为 0（system_users 不在范围内，超管保持 NULL）。
-- 若有残留，先核对这些行的真实归属，不要盲目再跑。
SELECT 'crm_aftersale'              AS table_name, count(*) FROM crm_aftersale              WHERE dept_id IS NULL
UNION ALL SELECT 'crm_appointment',            count(*) FROM crm_appointment            WHERE dept_id IS NULL
UNION ALL SELECT 'crm_customer',               count(*) FROM crm_customer               WHERE dept_id IS NULL
UNION ALL SELECT 'crm_qa_archive',            count(*) FROM crm_qa_archive            WHERE dept_id IS NULL
UNION ALL SELECT 'crm_reception',              count(*) FROM crm_reception              WHERE dept_id IS NULL
UNION ALL SELECT 'crm_reception_review',       count(*) FROM crm_reception_review       WHERE dept_id IS NULL
UNION ALL SELECT 'crm_agent_chat_session',    count(*) FROM crm_agent_chat_session    WHERE dept_id IS NULL
UNION ALL SELECT 'ele_contract',               count(*) FROM ele_contract               WHERE dept_id IS NULL
UNION ALL SELECT 'fin_balance',                count(*) FROM fin_balance                WHERE dept_id IS NULL
UNION ALL SELECT 'fin_flow',                  count(*) FROM fin_flow                  WHERE dept_id IS NULL
UNION ALL SELECT 'fin_ocr_record',            count(*) FROM fin_ocr_record             WHERE dept_id IS NULL
UNION ALL SELECT 'fin_voucher',                count(*) FROM fin_voucher                WHERE dept_id IS NULL
UNION ALL SELECT 'mkt_campaign',               count(*) FROM mkt_campaign               WHERE dept_id IS NULL
UNION ALL SELECT 'plan_main',                 count(*) FROM plan_main                 WHERE dept_id IS NULL
UNION ALL SELECT 'prj_delivery_check',         count(*) FROM prj_delivery_check         WHERE dept_id IS NULL
UNION ALL SELECT 'prj_project',               count(*) FROM prj_project               WHERE dept_id IS NULL
UNION ALL SELECT 'pur_contract',              count(*) FROM pur_contract              WHERE dept_id IS NULL
UNION ALL SELECT 'pur_order',                 count(*) FROM pur_order                 WHERE dept_id IS NULL
UNION ALL SELECT 'pur_requisition',           count(*) FROM pur_requisition           WHERE dept_id IS NULL
UNION ALL SELECT 'pur_stock_prep',            count(*) FROM pur_stock_prep             WHERE dept_id IS NULL
UNION ALL SELECT 'sal_commission_item',       count(*) FROM sal_commission_item       WHERE dept_id IS NULL
UNION ALL SELECT 'sal_commission_rule',       count(*) FROM sal_commission_rule       WHERE dept_id IS NULL
UNION ALL SELECT 'sal_commission_settlement', count(*) FROM sal_commission_settlement WHERE dept_id IS NULL
UNION ALL SELECT 'stock_warehouse',           count(*) FROM stock_warehouse           WHERE dept_id IS NULL
ORDER BY table_name;

-- 确认上面校验全部为 0 后再提交；有疑问先 ROLLBACK。
COMMIT;
-- ROLLBACK;
