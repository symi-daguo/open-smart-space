-- 模拟 HA 设备数据（仅用于开发验证 UI，正式部署前清理）
--
-- 为什么要造：本机真实只有 1 块电表且功率为 0，大屏上的
-- 「用电告警」「多电表汇总」「电压异常」这些分支根本走不到，
-- UI 交互没法完整验证。造数据是为了把分支都跑一遍。
--
-- 清理：执行 sql/cleanup-mock-devices.sql（或本文件末尾的清空语句）
-- 识别：entity_id 一律以 sensor.mock_ 开头，remark 带 [MOCK]，
--       不靠 id 范围、不靠名字猜，清的时候一条 SQL 就能找全。
--
-- 数据设计要求（为了能测到边界）：
--   客厅/厨房   功率 > 0     —— 测「正在用电」
--   主卧/阳台   功率小额     —— 测「待机功耗」
--   次卧        电压 195.4V  —— 测「电压偏低」告警
--   阳台        电压 248.7V  —— 测「电压偏高」告警
--   书房        全 0 且不可用 —— 测「离线电表」不参与汇总

DO $$
DECLARE
    v_instance BIGINT;
    v_project  BIGINT;
    v_tenant   BIGINT := 1;
BEGIN
    -- 复用现有实例，避免再造一个假的 HA 实例污染实例列表
    SELECT id, project_id INTO v_instance, v_project
    FROM iot_ha_instance WHERE deleted = 0 ORDER BY id LIMIT 1;

    IF v_instance IS NULL THEN
        RAISE NOTICE '没有可用实例，跳过模拟数据（先跑 verify-iot.py 建一个）';
        RETURN;
    END IF;

    -- 幂等：先清自己上次造的
    DELETE FROM iot_device WHERE entity_id LIKE 'sensor.mock_%';

    INSERT INTO iot_device
        (id, tenant_id, instance_id, entity_id, friendly_name, domain, device_class,
         area_name, project_id, room_name, state, available, last_changed, last_synced,
         remark, creator, updater, create_time, update_time)
    VALUES
    -- ===== 客厅：正常用电 =====
    (9100000000000000001, v_tenant, v_instance, 'sensor.mock_living_power',   'MOCK 客厅电表 功率',     'sensor', 'power',   '客厅', v_project, '客厅', '1250.5', true,  NOW(), NOW(), '[MOCK] 模拟数据', 'admin', 'admin', NOW(), NOW()),
    (9100000000000000002, v_tenant, v_instance, 'sensor.mock_living_energy',  'MOCK 客厅电表 累计电能', 'sensor', 'energy',  '客厅', v_project, '客厅', '328.4',  true,  NOW(), NOW(), '[MOCK] 模拟数据', 'admin', 'admin', NOW(), NOW()),
    (9100000000000000003, v_tenant, v_instance, 'sensor.mock_living_voltage', 'MOCK 客厅电表 A相电压',  'sensor', 'voltage', '客厅', v_project, '客厅', '230.2',  true,  NOW(), NOW(), '[MOCK] 模拟数据', 'admin', 'admin', NOW(), NOW()),
    (9100000000000000004, v_tenant, v_instance, 'sensor.mock_living_current', 'MOCK 客厅电表 A相电流',  'sensor', 'current', '客厅', v_project, '客厅', '5.4',    true,  NOW(), NOW(), '[MOCK] 模拟数据', 'admin', 'admin', NOW(), NOW()),

    -- ===== 厨房：大功率（空调/烤箱量级）=====
    (9100000000000000011, v_tenant, v_instance, 'sensor.mock_kitchen_power',   'MOCK 厨房电表 功率',     'sensor', 'power',   '厨房', v_project, '厨房', '2450.8', true,  NOW(), NOW(), '[MOCK] 模拟数据', 'admin', 'admin', NOW(), NOW()),
    (9100000000000000012, v_tenant, v_instance, 'sensor.mock_kitchen_energy',  'MOCK 厨房电表 累计电能', 'sensor', 'energy',  '厨房', v_project, '厨房', '512.3',  true,  NOW(), NOW(), '[MOCK] 模拟数据', 'admin', 'admin', NOW(), NOW()),
    (9100000000000000013, v_tenant, v_instance, 'sensor.mock_kitchen_voltage', 'MOCK 厨房电表 A相电压',  'sensor', 'voltage', '厨房', v_project, '厨房', '228.9',  true,  NOW(), NOW(), '[MOCK] 模拟数据', 'admin', 'admin', NOW(), NOW()),
    (9100000000000000014, v_tenant, v_instance, 'sensor.mock_kitchen_current', 'MOCK 厨房电表 A相电流',  'sensor', 'current', '厨房', v_project, '厨房', '10.7',   true,  NOW(), NOW(), '[MOCK] 模拟数据', 'admin', 'admin', NOW(), NOW()),

    -- ===== 主卧：待机功耗 =====
    (9100000000000000021, v_tenant, v_instance, 'sensor.mock_bedroom_power',   'MOCK 主卧电表 功率',     'sensor', 'power',   '主卧', v_project, '主卧', '380.2',  true,  NOW(), NOW(), '[MOCK] 模拟数据', 'admin', 'admin', NOW(), NOW()),
    (9100000000000000022, v_tenant, v_instance, 'sensor.mock_bedroom_energy',  'MOCK 主卧电表 累计电能', 'sensor', 'energy',  '主卧', v_project, '主卧', '156.8',  true,  NOW(), NOW(), '[MOCK] 模拟数据', 'admin', 'admin', NOW(), NOW()),
    (9100000000000000023, v_tenant, v_instance, 'sensor.mock_bedroom_voltage', 'MOCK 主卧电表 A相电压',  'sensor', 'voltage', '主卧', v_project, '主卧', '231.5',  true,  NOW(), NOW(), '[MOCK] 模拟数据', 'admin', 'admin', NOW(), NOW()),
    (9100000000000000024, v_tenant, v_instance, 'sensor.mock_bedroom_current', 'MOCK 主卧电表 A相电流',  'sensor', 'current', '主卧', v_project, '主卧', '1.6',    true,  NOW(), NOW(), '[MOCK] 模拟数据', 'admin', 'admin', NOW(), NOW()),

    -- ===== 次卧：电压偏低（195.4V，低于 198 判异常）=====
    (9100000000000000031, v_tenant, v_instance, 'sensor.mock_second_power',   'MOCK 次卧电表 功率',     'sensor', 'power',   '次卧', v_project, '次卧', '0.0',    true,  NOW(), NOW(), '[MOCK] 模拟数据', 'admin', 'admin', NOW(), NOW()),
    (9100000000000000032, v_tenant, v_instance, 'sensor.mock_second_energy',  'MOCK 次卧电表 累计电能', 'sensor', 'energy',  '次卧', v_project, '次卧', '89.2',   true,  NOW(), NOW(), '[MOCK] 模拟数据', 'admin', 'admin', NOW(), NOW()),
    (9100000000000000033, v_tenant, v_instance, 'sensor.mock_second_voltage', 'MOCK 次卧电表 A相电压',  'sensor', 'voltage', '次卧', v_project, '次卧', '195.4',  true,  NOW(), NOW(), '[MOCK] 模拟数据', 'admin', 'admin', NOW(), NOW()),
    (9100000000000000034, v_tenant, v_instance, 'sensor.mock_second_current', 'MOCK 次卧电表 A相电流',  'sensor', 'current', '次卧', v_project, '次卧', '0.0',    true,  NOW(), NOW(), '[MOCK] 模拟数据', 'admin', 'admin', NOW(), NOW()),

    -- ===== 阳台：电压偏高（248.7V，高于 242 判异常）=====
    (9100000000000000041, v_tenant, v_instance, 'sensor.mock_balcony_power',   'MOCK 阳台电表 功率',     'sensor', 'power',   '阳台', v_project, '阳台', '120.0',  true,  NOW(), NOW(), '[MOCK] 模拟数据', 'admin', 'admin', NOW(), NOW()),
    (9100000000000000042, v_tenant, v_instance, 'sensor.mock_balcony_energy',  'MOCK 阳台电表 累计电能', 'sensor', 'energy',  '阳台', v_project, '阳台', '45.6',   true,  NOW(), NOW(), '[MOCK] 模拟数据', 'admin', 'admin', NOW(), NOW()),
    (9100000000000000043, v_tenant, v_instance, 'sensor.mock_balcony_voltage', 'MOCK 阳台电表 A相电压',  'sensor', 'voltage', '阳台', v_project, '阳台', '248.7',  true,  NOW(), NOW(), '[MOCK] 模拟数据', 'admin', 'admin', NOW(), NOW()),
    (9100000000000000044, v_tenant, v_instance, 'sensor.mock_balcony_current', 'MOCK 阳台电表 A相电流',  'sensor', 'current', '阳台', v_project, '阳台', '0.5',    true,  NOW(), NOW(), '[MOCK] 模拟数据', 'admin', 'admin', NOW(), NOW()),

    -- ===== 书房：离线电表（available=false，state=unavailable）=====
    -- 用来验证「不可用实体不能当成 0 参与计算」，也不能让电压平均被拉低
    (9100000000000000051, v_tenant, v_instance, 'sensor.mock_study_power',   'MOCK 书房电表 功率',     'sensor', 'power',   '书房', v_project, '书房', 'unavailable', false, NOW(), NOW(), '[MOCK] 模拟数据', 'admin', 'admin', NOW(), NOW()),
    (9100000000000000052, v_tenant, v_instance, 'sensor.mock_study_energy',  'MOCK 书房电表 累计电能', 'sensor', 'energy',  '书房', v_project, '书房', '77.7',        false, NOW(), NOW(), '[MOCK] 模拟数据', 'admin', 'admin', NOW(), NOW()),
    (9100000000000000053, v_tenant, v_instance, 'sensor.mock_study_voltage', 'MOCK 书房电表 A相电压',  'sensor', 'voltage', '书房', v_project, '书房', 'unavailable', false, NOW(), NOW(), '[MOCK] 模拟数据', 'admin', 'admin', NOW(), NOW()),
    (9100000000000000054, v_tenant, v_instance, 'sensor.mock_study_current', 'MOCK 书房电表 A相电流',  'sensor', 'current', '书房', v_project, '书房', 'unavailable', false, NOW(), NOW(), '[MOCK] 模拟数据', 'admin', 'admin', NOW(), NOW()),

    -- ===== 非能耗设备：验证「不会被算进电表」=====
    (9100000000000000061, v_tenant, v_instance, 'sensor.mock_temp_living', 'MOCK 客厅温度', 'sensor', 'temperature', '客厅', v_project, '客厅', '24.5', true, NOW(), NOW(), '[MOCK] 模拟数据', 'admin', 'admin', NOW(), NOW()),
    (9100000000000000062, v_tenant, v_instance, 'switch.mock_light_living', 'MOCK 客厅主灯', 'switch', 'switch',     '客厅', v_project, '客厅', 'on',   true, NOW(), NOW(), '[MOCK] 模拟数据', 'admin', 'admin', NOW(), NOW())
    ON CONFLICT (id) DO NOTHING;

    RAISE NOTICE '模拟数据已写入：5 块电表（含 2 个电压异常、1 个离线）+ 2 个非能耗设备';
END $$;
