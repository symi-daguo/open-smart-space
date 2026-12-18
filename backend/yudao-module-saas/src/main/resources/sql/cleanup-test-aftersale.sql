-- 清理「客户已删、工单还在」的验证残留
--
-- 背景（2026-10-30 排查）：
--   库里曾有 10 张存活工单挂在已删除的客户上。逐条看过，**全部是验证脚本造的**：
--     客户名形如「审查验证237339-张伟」「审查验证237534-结算客户」
--     问题描述是「处理人校验」「结算验证」「免费单」「归档降级」—— 全是测试用例名
--     日期集中在 2026-10-29，就是我们自己做回归的那天
--   所以它们不符合任何业务需求，属于脏数据。
--
-- 现在还要不要清：**要**。它们会污染售后统计（工单总数、状态分布），
-- 让「待处理 2 单」这种数字对不上真实业务。
--
-- 识别方式：按「测试命名特征 + 客户已删」双重条件，不按 id 硬编码 ——
--   id 每个环境都不一样，写死了换台机器就清错。
--   条件收紧到「客户已删」是保险：真实业务里就算有人写「结算验证」，
--   只要客户还在，这条 SQL 也不会碰它。
--
-- 用法：
--   1) 先跑「核对」段看会清掉哪些，确认是测试数据
--   2) 再跑「清理」段
--   3) 最后跑一遍核对，应为 0

-- ============ 核对（先看） ============
SELECT a.ticket_no, a.status, c.name AS 客户名, a.problem_desc, a.create_time::date AS 日期
FROM crm_aftersale a
JOIN crm_customer c ON c.id = a.customer_id
WHERE a.deleted = 0
  AND c.deleted = 1
  AND (c.name LIKE '审查验证%'
       OR a.problem_desc IN ('处理人校验', '结算验证', '免费单', '归档降级'));

-- ============ 清理（确认后再跑） ============
-- 软删工单，不物理删：出问题还能捞回来
UPDATE crm_aftersale a
SET deleted = 1, update_time = NOW()
FROM crm_customer c
WHERE c.id = a.customer_id
  AND a.deleted = 0
  AND c.deleted = 1
  AND (c.name LIKE '审查验证%'
       OR a.problem_desc IN ('处理人校验', '结算验证', '免费单', '归档降级'));

-- ============ 复核（应为 0） ============
SELECT count(*) AS 剩余孤儿工单
FROM crm_aftersale a
JOIN crm_customer c ON c.id = a.customer_id
WHERE a.deleted = 0 AND c.deleted = 1;
