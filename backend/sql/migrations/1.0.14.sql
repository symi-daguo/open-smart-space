-- =============================================================================
-- 1.0.14 增量迁移（幂等，可被 deploy/local/up.sh 用 psql -v ON_ERROR_STOP=1 重复执行）
--
-- 覆盖项：
--   1) iot_space_package            3D 空间包（manifest / stats / 包哈希 / 存储目录）
--   2) iot_space_object_binding     对象 → HA 设备绑定（提案 / 保存 / 解绑）
--   3) iot_space_object_transform    对象位姿 / 缩放覆盖行（transform 表只存覆盖）
--   4) iot_space_scene_binding      场景 → HA 原生实体 / 本地场景绑定
--   5) 菜单 901500（3D空间）+ 按钮 901501~901507，并对超管角色 role_id=1 授权
-- 表数量 222 → 226；全部 CREATE TABLE IF NOT EXISTS / 条件 INSERT，重复执行 0 错误。
--
-- 说明：菜单 id 未采用方案初稿的 901200~901207（该段已被客户池 / 离职转移占用），
-- 实际落在空闲段 901500~901507；权限串与方案一致（saas:iot:space3d:*）。
-- =============================================================================

-- -------------------- 1) iot_space_package 空间包 --------------------

CREATE TABLE IF NOT EXISTS public.iot_space_package (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    project_id bigint,
    instance_id bigint,
    package_id character varying(64) NOT NULL,
    version character varying(32) NOT NULL,
    schema_version character varying(16),
    kind character varying(16),
    title character varying(128),
    units character varying(16),
    coordinate_system character varying(32),
    scale_mode character varying(16),
    min_ha_version character varying(16),
    storage_root character varying(255),
    bundle_sha256 char(64),
    bundle_bytes bigint,
    file_count integer,
    stats_json jsonb,
    manifest_json jsonb,
    status smallint DEFAULT 1 NOT NULL,
    revision integer NOT NULL DEFAULT 0,
    imported_at timestamp without time zone,
    remark character varying(255),
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'iot_space_package_pkey'
    ) THEN
        ALTER TABLE public.iot_space_package ADD CONSTRAINT iot_space_package_pkey PRIMARY KEY (id);
    END IF;
END $$;

-- 同租户同 package_id + version 唯一（不含 deleted：删除后可重新导入）
CREATE UNIQUE INDEX IF NOT EXISTS uk_iot_space_package_pkg
    ON public.iot_space_package USING btree (tenant_id, package_id, version);

CREATE INDEX IF NOT EXISTS idx_iot_space_package_project
    ON public.iot_space_package USING btree (tenant_id, project_id) WHERE (deleted = 0);

CREATE INDEX IF NOT EXISTS idx_iot_space_package_instance
    ON public.iot_space_package USING btree (tenant_id, instance_id) WHERE (deleted = 0);

COMMENT ON TABLE public.iot_space_package IS '3D 空间包：manifest / stats / 整包哈希与存储目录快照';
COMMENT ON COLUMN public.iot_space_package.package_id IS '包业务标识（manifest.package_id，对外字段名 packageKey）';
COMMENT ON COLUMN public.iot_space_package.version IS '包版本（semver 风格）';
COMMENT ON COLUMN public.iot_space_package.storage_root IS '相对租户/包目录的存储根（{root}/{tenantId}/{packageDbId}/），不含包二进制入库';
COMMENT ON COLUMN public.iot_space_package.bundle_sha256 IS '上传 zip 字节的 SHA-256；导出时经 X-Bundle-Sha256 响应头回传';
COMMENT ON COLUMN public.iot_space_package.stats_json IS '包统计 JSON（对象/房间/分区/场景/模型计数等），必须走 JsonbTypeHandler';
COMMENT ON COLUMN public.iot_space_package.manifest_json IS '包 manifest 原文 JSON，必须走 JsonbTypeHandler';
COMMENT ON COLUMN public.iot_space_package.status IS '1=正常 0=停用';
COMMENT ON COLUMN public.iot_space_package.revision IS '包乐观锁版本号，随更新递增';

-- -------------------- 2) iot_space_object_binding 对象绑定 --------------------

CREATE TABLE IF NOT EXISTS public.iot_space_object_binding (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    package_id bigint NOT NULL,
    object_id character varying(64) NOT NULL,
    device_uid character varying(64),
    device_id bigint,
    instance_id bigint,
    entity_id character varying(128),
    domain character varying(32),
    friendly_name character varying(128),
    match_level character varying(16),
    confidence numeric(5,2),
    gaps_json jsonb,
    source character varying(16),
    bind_status smallint DEFAULT 1 NOT NULL,
    revision integer NOT NULL DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'iot_space_object_binding_pkey'
    ) THEN
        ALTER TABLE public.iot_space_object_binding ADD CONSTRAINT iot_space_object_binding_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_iot_space_object_binding_obj
    ON public.iot_space_object_binding USING btree (package_id, object_id);

CREATE INDEX IF NOT EXISTS idx_iot_space_object_binding_device
    ON public.iot_space_object_binding USING btree (tenant_id, device_id) WHERE (deleted = 0);

CREATE INDEX IF NOT EXISTS idx_iot_space_object_binding_status
    ON public.iot_space_object_binding USING btree (package_id, bind_status);

COMMENT ON TABLE public.iot_space_object_binding IS '空间对象 → HA 设备绑定（提案/保存/解绑；解绑删除行）';
COMMENT ON COLUMN public.iot_space_object_binding.package_id IS '所属空间包 iot_space_package.id';
COMMENT ON COLUMN public.iot_space_object_binding.object_id IS '包内对象标识（manifest.objects[].object_id）';
COMMENT ON COLUMN public.iot_space_object_binding.device_uid IS '对象声明的设备 UID（包内唯一）';
COMMENT ON COLUMN public.iot_space_object_binding.device_id IS '绑定的本地设备 iot_device.id';
COMMENT ON COLUMN public.iot_space_object_binding.instance_id IS '绑定设备所属 HA 实例';
COMMENT ON COLUMN public.iot_space_object_binding.entity_id IS 'HA 实体 ID';
COMMENT ON COLUMN public.iot_space_object_binding.match_level IS '匹配级别：exact / uid / name / none';
COMMENT ON COLUMN public.iot_space_object_binding.confidence IS '匹配置信度 0.00~1.00';
COMMENT ON COLUMN public.iot_space_object_binding.gaps_json IS '候选差距说明 JSON，必须走 JsonbTypeHandler';
COMMENT ON COLUMN public.iot_space_object_binding.source IS 'manual=手动绑定 auto=自动提案绑定';
COMMENT ON COLUMN public.iot_space_object_binding.bind_status IS '1=已绑 0=未绑（解绑删除行）';
COMMENT ON COLUMN public.iot_space_object_binding.revision IS '绑定乐观锁版本号，每次写入 +1';

-- -------------------- 3) iot_space_object_transform 对象变换覆盖 --------------------

CREATE TABLE IF NOT EXISTS public.iot_space_object_transform (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    package_id bigint NOT NULL,
    object_id character varying(64) NOT NULL,
    anchor_x numeric(12,3),
    anchor_y numeric(12,3),
    anchor_z numeric(12,3),
    rot_x numeric(10,3) DEFAULT 0,
    rot_y numeric(10,3) DEFAULT 0,
    rot_z numeric(10,3) DEFAULT 0,
    scale_x numeric(10,3) DEFAULT 1,
    scale_y numeric(10,3) DEFAULT 1,
    scale_z numeric(10,3) DEFAULT 1,
    source character varying(16) DEFAULT 'override',
    revision integer NOT NULL DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'iot_space_object_transform_pkey'
    ) THEN
        ALTER TABLE public.iot_space_object_transform ADD CONSTRAINT iot_space_object_transform_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_iot_space_object_transform_obj
    ON public.iot_space_object_transform USING btree (package_id, object_id);

COMMENT ON TABLE public.iot_space_object_transform IS '空间对象位姿/缩放覆盖行；transform 表只存覆盖，未覆盖项从 manifest 动态计算';
COMMENT ON COLUMN public.iot_space_object_transform.anchor_x IS '锚点 X（米）';
COMMENT ON COLUMN public.iot_space_object_transform.anchor_y IS '锚点 Y（米）';
COMMENT ON COLUMN public.iot_space_object_transform.anchor_z IS '锚点 Z（米）';
COMMENT ON COLUMN public.iot_space_object_transform.rot_x IS '绕 X 轴旋转角（度）';
COMMENT ON COLUMN public.iot_space_object_transform.rot_y IS '绕 Y 轴旋转角（度）';
COMMENT ON COLUMN public.iot_space_object_transform.rot_z IS '绕 Z 轴旋转角（度）';
COMMENT ON COLUMN public.iot_space_object_transform.scale_x IS 'X 缩放系数';
COMMENT ON COLUMN public.iot_space_object_transform.scale_y IS 'Y 缩放系数';
COMMENT ON COLUMN public.iot_space_object_transform.scale_z IS 'Z 缩放系数';
COMMENT ON COLUMN public.iot_space_object_transform.source IS 'override=人工覆盖；manifest=来自包默认值（不落库）';
COMMENT ON COLUMN public.iot_space_object_transform.revision IS '变换乐观锁版本号，每次写入 +1';

-- -------------------- 4) iot_space_scene_binding 场景绑定 --------------------

CREATE TABLE IF NOT EXISTS public.iot_space_scene_binding (
    id bigint NOT NULL,
    tenant_id bigint DEFAULT 0 NOT NULL,
    package_id bigint NOT NULL,
    scene_key character varying(64) NOT NULL,
    scene_id bigint,
    native_entity_id character varying(128),
    name character varying(128),
    action_count integer,
    revision integer NOT NULL DEFAULT 0,
    creator character varying(64) DEFAULT ''::character varying NOT NULL,
    create_time timestamp without time zone DEFAULT now() NOT NULL,
    updater character varying(64) DEFAULT ''::character varying NOT NULL,
    update_time timestamp without time zone DEFAULT now() NOT NULL,
    deleted smallint DEFAULT 0 NOT NULL
);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'iot_space_scene_binding_pkey'
    ) THEN
        ALTER TABLE public.iot_space_scene_binding ADD CONSTRAINT iot_space_scene_binding_pkey PRIMARY KEY (id);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_iot_space_scene_binding_scene
    ON public.iot_space_scene_binding USING btree (package_id, scene_key);

CREATE INDEX IF NOT EXISTS idx_iot_space_scene_binding_scene_id
    ON public.iot_space_scene_binding USING btree (scene_id);

COMMENT ON TABLE public.iot_space_scene_binding IS '空间场景 → HA 原生实体 / 本地场景绑定';
COMMENT ON COLUMN public.iot_space_scene_binding.package_id IS '所属空间包 iot_space_package.id';
COMMENT ON COLUMN public.iot_space_scene_binding.scene_key IS '包内场景标识（manifest.scenes[].scene_key）';
COMMENT ON COLUMN public.iot_space_scene_binding.scene_id IS '绑定的本地场景 iot_scene.id';
COMMENT ON COLUMN public.iot_space_scene_binding.native_entity_id IS 'HA 原生场景实体 ID（scene.xxx），为空表示未绑原生';
COMMENT ON COLUMN public.iot_space_scene_binding.name IS '场景显示名（冗余自 manifest）';
COMMENT ON COLUMN public.iot_space_scene_binding.action_count IS '场景动作条数（冗余自 manifest）';
COMMENT ON COLUMN public.iot_space_scene_binding.revision IS '场景绑定乐观锁版本号，每次写入 +1';

-- -------------------- 5) 菜单与授权（幂等） --------------------

-- 5.1 页面菜单：901500「3D空间」（IoT 父级 901000）
INSERT INTO public.system_menu
    (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
     status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
SELECT 901500, '3D空间', '', 2, 8, 901000, 'space3d', 'ep:box',
    'saas/iot/space3d/index', 'SaasIotSpace3d',
    0, true, true, true, '1', now(), '1', now(), 0
WHERE NOT EXISTS (SELECT 1 FROM public.system_menu WHERE id = 901500);

-- 5.2 按钮菜单：901501 查询 / 901502 导入 / 901503 导出 / 901504 删除 /
--                 901505 绑定 / 901506 变换 / 901507 场景
INSERT INTO public.system_menu
    (id, name, permission, type, sort, parent_id, path, icon, component, component_name,
     status, visible, keep_alive, always_show, creator, create_time, updater, update_time, deleted)
SELECT v.id, v.name, v.permission, 3, v.sort, 901500, '', '', NULL, NULL,
    0, true, true, true, '1', now(), '1', now(), 0
FROM (VALUES
    (901501, '空间包查询', 'saas:iot:space3d:query',    1),
    (901502, '空间包导入', 'saas:iot:space3d:import',   2),
    (901503, '空间包导出', 'saas:iot:space3d:export',  3),
    (901504, '空间包删除', 'saas:iot:space3d:delete',  4),
    (901505, '对象绑定',   'saas:iot:space3d:binding',  5),
    (901506, '对象变换',   'saas:iot:space3d:transform', 6),
    (901507, '场景绑定',   'saas:iot:space3d:scene',    7)
) AS v(id, name, permission, sort)
WHERE NOT EXISTS (SELECT 1 FROM public.system_menu m WHERE m.id = v.id);

-- 5.3 超管角色（role_id=1）授权上述菜单；已存在则跳过
INSERT INTO public.system_role_menu
    (id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)
SELECT 991500 + (v.menu_id - 901500), 1, v.menu_id, '1', now(), '1', now(), 0, 0
FROM (VALUES (901500), (901501), (901502), (901503), (901504), (901505), (901506), (901507)) AS v(menu_id)
WHERE NOT EXISTS (
    SELECT 1 FROM public.system_role_menu rm WHERE rm.role_id = 1 AND rm.menu_id = v.menu_id
);

-- 5.4 软删兜底：历史上被软删的同 id 菜单，重新导入时恢复为可见未删
UPDATE public.system_menu SET deleted = 0, visible = true, update_time = now()
WHERE id IN (901500, 901501, 901502, 901503, 901504, 901505, 901506, 901507) AND deleted = 1;
