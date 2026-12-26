-- 清理模拟数据（正式部署前必跑）
--
-- 识别靠 entity_id 前缀，不靠 id 范围、不猜名字：
--   sensor.mock_*  电表与传感器
--   switch.mock_*  开关
-- 跑完可以用末尾的核对语句确认清干净了。

DELETE FROM iot_device
WHERE entity_id LIKE 'sensor.mock_%'
   OR entity_id LIKE 'switch.mock_%'
   OR remark LIKE '[MOCK]%';

-- 核对：应该返回 0
SELECT count(*) AS 剩余模拟设备
FROM iot_device
WHERE entity_id LIKE 'sensor.mock_%'
   OR entity_id LIKE 'switch.mock_%'
   OR remark LIKE '[MOCK]%';


-- ============================================================
-- 下面两项不自动处理（怕误删真实数据），但上线前必须人工确认
-- ============================================================

-- 1) 测试期改过的 state
--    本地验证「设备状态」面板时，把 8 台灯 UPDATE 成了 on。
--    下一次 HA 同步会覆盖回真实值 —— 前提是 token 有效。
--    核对：select count(*) from iot_device where deleted=0 and domain='light' and state='on';
--    数量明显偏多且 HA 那边实际没开，就是残留。重跑一次同步，别手工改 state。

-- 2) area_name 是不是真实值
--    同步是「只填空值、不覆盖已有值」，所以测试期手工填的假 area 会**永久挡住真值**。
--    本地开发库曾用 UPDATE 批量填过（客厅/主卧/书房等），已置空。
--    核对：select area_name, count(*) from iot_device
--          where deleted=0 and area_name is not null and area_name <> ''
--          group by area_name order by 2 desc;
--    如果这些值你没在 HA 配过、也没在后台录过，就是测试残留。
--    按 id 清，不要按名字批量清（正式环境里「客厅」可能是真实房间名）：
--    update iot_device set area_name = null where id in (...);
