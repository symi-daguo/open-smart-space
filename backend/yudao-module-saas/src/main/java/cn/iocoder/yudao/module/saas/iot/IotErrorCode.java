/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.iot;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * IoT 模块错误码
 *
 * 号段划分（三个模块共用这一个文件，**只追加自己的段，不要重写整个文件**）：
 *   1_100_010_0xx  场景（Scene）           —— 场景模块
 *   1_100_010_1xx  下发（Dispatch）        —— 场景模块
 *   1_100_011_0xx  HA 实例（Instance）     —— 实例模块
 *   1_100_011_1xx  frp 配置                —— 实例模块
 *   1_100_012_xxx  设备（Device）          —— 设备模块
 *
 * 说明：
 *   单独建文件而不是往 enums/ErrorCodeConstants 里塞 —— 那个文件是全板块共用的，
 *   并行开发时多人改同一个文件必然冲突。但三个 IoT 子模块又确实共用一个文件，
 *   所以用号段把它们分开：追加时只在自己那段里加，别人的段落原样保留。
 */
public interface IotErrorCode {

    // ==================== 场景 1_100_010_0xx ====================

    ErrorCode SCENE_NOT_EXISTS = new ErrorCode(1_100_010_000, "场景不存在");
    ErrorCode SCENE_NAME_DUPLICATE = new ErrorCode(1_100_010_001, "已存在同名场景「{}」，请换一个名称");
    ErrorCode SCENE_ACTIONS_EMPTY = new ErrorCode(1_100_010_002, "场景至少需要一个动作，否则下发出去什么都不会发生");
    ErrorCode SCENE_ACTION_INVALID = new ErrorCode(1_100_010_003, "第 {} 个动作不完整：entityId / domain / service 都不能为空");
    ErrorCode SCENE_DEFINITION_INVALID = new ErrorCode(1_100_010_004, "场景动作定义不是合法的 JSON：{}");
    ErrorCode SCENE_PUBLISHED_CANNOT_DELETE = new ErrorCode(1_100_010_005, "已发布或已停用的场景不能删除，请先停用并保留审计线索");
    ErrorCode SCENE_STATUS_INVALID = new ErrorCode(1_100_010_006, "场景状态流转不合法：{}");
    ErrorCode SCENE_NOT_PUBLISHED = new ErrorCode(1_100_010_007, "场景当前是草稿或已停用，请先发布再下发");
    ErrorCode SCENE_VARIABLES_INVALID = new ErrorCode(1_100_010_008, "变量定义不是合法的 JSON：{}");
    ErrorCode SCENE_VARIABLE_MISSING = new ErrorCode(1_100_010_009, "场景变量缺失：{}，请补充后再下发");
    ErrorCode SCENE_CATEGORY_INVALID = new ErrorCode(1_100_010_010, "场景分类只能是 回家 / 离家 / 观影 / 就餐 / 睡眠 / 起夜 / 会客 / 晨起 / 安防 / 全屋 / 自定义");
    // 以下 2 条是自动触发能力的增量（1_100_010_0xx 段内还有号，不另起新段）
    ErrorCode SCENE_TRIGGER_INVALID = new ErrorCode(1_100_010_011, "场景触发条件不合法：{}");
    ErrorCode SCENE_TRIGGER_NO_INSTANCE = new ErrorCode(1_100_010_012, "触发条件里的实体 {} 找不到所属 HA 实例，请先在「设备列表」里同步设备，或在条件里明确指定 instanceId");

    // ==================== 下发 1_100_010_1xx ====================

    ErrorCode DISPATCH_NOT_EXISTS = new ErrorCode(1_100_010_100, "下发记录不存在");
    ErrorCode DISPATCH_NOT_RETRYABLE = new ErrorCode(1_100_010_101, "只有失败（部分失败/全部失败）的下发记录才能重试，当前状态：{}");
    ErrorCode DISPATCH_SCENE_REQUIRED = new ErrorCode(1_100_010_102, "请选择要下发的场景");
    ErrorCode DISPATCH_INSTANCE_REQUIRED = new ErrorCode(1_100_010_103, "请选择要下发到哪个 HA 实例");
    ErrorCode HA_ENDPOINT_NOT_CONFIGURED = new ErrorCode(1_100_010_104, "HA 实例 {} 的连接信息未配置（baseUrl / token 为空），无法下发");
    ErrorCode HA_INSTANCE_NOT_FOUND = new ErrorCode(1_100_010_105, "HA 实例 {} 不存在或已被删除");

    // ==================== HA 实例 1_100_011_0xx（实例模块维护） ====================

    ErrorCode INSTANCE_NOT_EXISTS = new ErrorCode(1_100_011_000, "HA 实例不存在");
    ErrorCode INSTANCE_NAME_DUPLICATE = new ErrorCode(1_100_011_001, "已存在同名实例「{}」，请换一个名称");
    ErrorCode INSTANCE_URL_INVALID = new ErrorCode(1_100_011_002, "实例地址不合法，必须是 http(s)://host:port 形式");
    ErrorCode INSTANCE_HAS_DEVICES = new ErrorCode(1_100_011_003, "这个实例下还挂着 {} 台设备，请先解绑或删除设备后再删实例");
    // 以下 5 条由实例模块追加（连接测试要把失败原因当「消息文本」写进 last_error，
    // 所以它们除了 exception() 之外还会被 doFormat() 用到 —— 光搜 exception( 会漏掉）
    ErrorCode INSTANCE_CONNECT_FAILED = new ErrorCode(1_100_011_004, "无法连接到 {}，请检查地址与网络（{}）");
    ErrorCode INSTANCE_TOKEN_INVALID = new ErrorCode(1_100_011_005, "令牌无效或已过期");
    ErrorCode INSTANCE_TOKEN_REQUIRED = new ErrorCode(1_100_011_007, "该实例还没有配置访问令牌，请先填写令牌再测试连接");
    ErrorCode INSTANCE_NOT_HA = new ErrorCode(1_100_011_008, "{} 有响应但不像是 Home Assistant，请确认地址是否填错");
    ErrorCode INSTANCE_HTTP_ERROR = new ErrorCode(1_100_011_009, "{} 返回了 HTTP {}，请检查该地址是否为 Home Assistant");

    // ==================== frp 配置 1_100_011_1xx（实例模块维护） ====================

    ErrorCode FRP_SERVER_PORT_INVALID = new ErrorCode(1_100_011_100, "frp 服务端端口必须在 1-65535 之间");
    ErrorCode FRP_REMOTE_PORT_INVALID = new ErrorCode(1_100_011_101, "frp 远程端口必须在 1-65535 之间");

    // ==================== 设备 1_100_012_xxx（设备模块维护） ====================

    ErrorCode DEVICE_NOT_EXISTS = new ErrorCode(1_100_012_000, "设备不存在");
    ErrorCode DEVICE_INSTANCE_REQUIRED = new ErrorCode(1_100_012_001, "请选择设备所属的 HA 实例");
    ErrorCode DEVICE_TOKEN_MISSING = new ErrorCode(1_100_012_002, "该 HA 实例没有配置长期访问令牌，无法同步设备");
    ErrorCode DEVICE_SYNC_FAILED = new ErrorCode(1_100_012_003, "设备同步失败：{}");
    ErrorCode DEVICE_STATE_REFRESH_FAILED = new ErrorCode(1_100_012_004, "刷新设备状态失败：{}");
    ErrorCode DEVICE_ENTITY_NOT_FOUND = new ErrorCode(1_100_012_005, "HA 里找不到实体 {}，可能已被删除");
    ErrorCode DEVICE_BATCH_BIND_EMPTY = new ErrorCode(1_100_012_006, "请先选择要关联的设备");

    // ---- 卡片控制（0.0.2 增量，同属设备段） ----

    ErrorCode DEVICE_CONTROL_NOT_SUPPORTED = new ErrorCode(1_100_012_010, "{} 类型的设备不支持直接控制（传感器只读）");
    ErrorCode DEVICE_CONTROL_SERVICE_INVALID = new ErrorCode(1_100_012_011, "{} 类型的设备不支持服务「{}」，请检查前端传的服务名");
    ErrorCode DEVICE_CONTROL_PARAM_OUT_OF_RANGE = new ErrorCode(1_100_012_012, "参数 {} 超出允许范围（{} ~ {}）");
    ErrorCode DEVICE_CONTROL_NO_ENDPOINT = new ErrorCode(1_100_012_013, "实例 {} 的连接信息不可用，无法下发控制指令");


    // ==================== 空间树 1_100_013_xxx（空间管理模块） ====================

    ErrorCode SPACE_NOT_EXISTS = new ErrorCode(1_100_013_000, "空间不存在");
    ErrorCode SPACE_NAME_DUPLICATE = new ErrorCode(1_100_013_001, "同级下已存在「{}」，请换一个名称");
    ErrorCode SPACE_PROJECT_REQUIRED = new ErrorCode(1_100_013_002, "请先选择空间所属的项目");
    ErrorCode SPACE_PARENT_INVALID = new ErrorCode(1_100_013_003, "上级空间不存在，或不属于同一个项目");
    ErrorCode SPACE_HAS_CHILDREN = new ErrorCode(1_100_013_004, "该空间下还有 {} 个子空间，请先删除子空间");
    ErrorCode SPACE_HAS_INSTANCES = new ErrorCode(1_100_013_005, "该空间下还挂着 {} 个 HA 实例，请先移走再删除");
    ErrorCode SPACE_TYPE_INVALID = new ErrorCode(1_100_013_006, "空间类型只能是 城市 / 楼栋 / 楼层 / 房间 / 其他");
    ErrorCode SPACE_DEPTH_EXCEEDED = new ErrorCode(1_100_013_007, "空间层级最多 5 层，当前已经是第 {} 层");
    ErrorCode SPACE_CROSS_PROJECT = new ErrorCode(1_100_013_008, "不能把空间挂到其它项目的空间下面");

    // ==================== frp 组网 1_100_014_xxx（frp 模块） ====================

    ErrorCode FRP_SERVER_NOT_EXISTS = new ErrorCode(1_100_014_000, "frp 服务端不存在");
    ErrorCode FRP_SERVER_NAME_DUPLICATE = new ErrorCode(1_100_014_001, "已存在同名 frp 服务端「{}」");
    ErrorCode FRP_PORT_RANGE_INVALID = new ErrorCode(1_100_014_002, "端口区间不合法：起始 {} 必须小于结束 {}，且都在 1024-65535");
    ErrorCode FRP_PORT_POOL_EXHAUSTED = new ErrorCode(1_100_014_003, "frp 服务端「{}」的端口区间已用尽（{}~{}），请扩大区间或换一台服务端");
    ErrorCode FRP_INSTANCE_NOT_ENABLED = new ErrorCode(1_100_014_004, "该实例还没启用 frp，请先生成客户端配置");
    ErrorCode FRP_INSTANCE_NO_PROJECT = new ErrorCode(1_100_014_005, "启用 frp 前请先把实例挂到项目上，否则生成的地址没人能定位");
    ErrorCode FRP_CONFIG_GENERATE_FAILED = new ErrorCode(1_100_014_006, "生成 frp 客户端配置失败：{}");
    // 以下 2 条是 014 段末尾追加的：需求里「删除服务端要拒绝」「停用的服务端不能再分配端口」
    // 这两条业务规则原号段没备码，用通用 invalidParam 表达会把「业务拒绝」说成「参数错误」
    ErrorCode FRP_SERVER_IN_USE = new ErrorCode(1_100_014_007, "frp 服务端「{}」上还有 {} 个实例在使用，请先停用这些隧道");
    ErrorCode FRP_SERVER_DISABLED = new ErrorCode(1_100_014_008, "frp 服务端「{}」已停用，请先在服务端列表里启用它");

    // ==================== 数据看板 1_100_015_xxx（看板模块） ====================

    ErrorCode DASHBOARD_PROJECT_REQUIRED = new ErrorCode(1_100_015_000, "请先选择要查看的项目");

    // ==================== 实例授权 1_100_016_xxx（授权模块） ====================

    ErrorCode GRANT_NOT_EXISTS = new ErrorCode(1_100_016_000, "授权记录不存在");
    ErrorCode GRANT_USER_REQUIRED = new ErrorCode(1_100_016_001, "请选择要授权的账号");
    ErrorCode GRANT_LEVEL_INVALID = new ErrorCode(1_100_016_002, "授权级别只能是 查看 / 控制 / 管理");
    ErrorCode GRANT_DUPLICATE = new ErrorCode(1_100_016_003, "该账号已获得这个实例的授权，请直接修改级别");
    ErrorCode GRANT_NO_ACCESS = new ErrorCode(1_100_016_004, "没有该 HA 实例的访问权限，请联系管理员分配");
    ErrorCode GRANT_NO_CONTROL = new ErrorCode(1_100_016_005, "对该 HA 实例只有查看权限，不能控制设备");
    ErrorCode GRANT_PROJECT_NO_INSTANCE = new ErrorCode(1_100_016_006, "项目 {} 下还没有 HA 实例，无从授权");
    ErrorCode GRANT_EXPIRE_INVALID = new ErrorCode(1_100_016_007, "到期时间必须晚于当前时间");
    ErrorCode GRANT_NO_MANAGE = new ErrorCode(1_100_016_008, "没有该 HA 实例的管理权限，不能修改实例配置或生成 frp 配置");

    // ==================== 设备告警 1_100_017_xxx（告警模块维护） ====================

    ErrorCode ALERT_RULE_NOT_EXISTS = new ErrorCode(1_100_017_000, "告警规则不存在");
    ErrorCode ALERT_RULE_NAME_DUPLICATE = new ErrorCode(1_100_017_001, "已存在同名告警规则「{}」，请换一个名称");
    ErrorCode ALERT_RULE_TYPE_INVALID = new ErrorCode(1_100_017_002, "告警类型只能是 1 实例离线 / 2 设备离线 / 3 设备数值阈值");
    ErrorCode ALERT_RULE_TARGET_REQUIRED = new ErrorCode(1_100_017_003, "告警规则「{}」必须指定监控对象，暂不支持「全部对象」");
    ErrorCode ALERT_RULE_THRESHOLD_REQUIRED = new ErrorCode(1_100_017_004, "设备数值阈值告警必须填写比较符（gt/gte/lt/lte/eq）与阈值");

    // ==================== 3D 空间包 1_100_054_xxx（space3d 模块） ====================
    // 号段 1_100_054_000 ~ 015；常量统一 SPACE_PACKAGE_* 前缀。

    ErrorCode SPACE_PACKAGE_NOT_EXISTS = new ErrorCode(1_100_054_000, "空间包不存在");
    ErrorCode SPACE_PACKAGE_EMPTY = new ErrorCode(1_100_054_001, "上传的空间包为空，请选择有效的 ZIP 包");
    ErrorCode SPACE_PACKAGE_TOO_LARGE = new ErrorCode(1_100_054_002, "空间包超出大小限制（{}）");
    ErrorCode SPACE_PACKAGE_TOO_MANY_FILES = new ErrorCode(1_100_054_003, "空间包文件条目过多（上限 {} 个）");
    ErrorCode SPACE_PACKAGE_UNSAFE_ARCHIVE = new ErrorCode(1_100_054_004, "空间包包含不安全的归档条目：{}");
    ErrorCode SPACE_PACKAGE_CHECKSUM_MISMATCH = new ErrorCode(1_100_054_005, "空间包文件校验和不一致：{}");
    ErrorCode SPACE_PACKAGE_SCHEMA_INVALID = new ErrorCode(1_100_054_006, "空间包 manifest 不合法：{}");
    ErrorCode SPACE_PACKAGE_VERSION_MISMATCH = new ErrorCode(1_100_054_007, "同租户同版本空间包内容不一致，请更换版本号或删除旧包");
    ErrorCode SPACE_PACKAGE_ASSET_UNSUPPORTED = new ErrorCode(1_100_054_008, "空间包含不支持的资产类型：{}");
    ErrorCode SPACE_PACKAGE_BINDING_CONFLICT = new ErrorCode(1_100_054_009, "对象「{}」与候选设备域「{}」不匹配");
    ErrorCode SPACE_PACKAGE_REVISION_CONFLICT = new ErrorCode(1_100_054_010, "记录已被他人修改，请刷新后重试");
    ErrorCode SPACE_PACKAGE_NOT_EMPTY = new ErrorCode(1_100_054_011, "空间包仍存在绑定 / 变换 / 场景记录，请先解除后再删除");
    ErrorCode SPACE_PACKAGE_ASSET_NOT_FOUND = new ErrorCode(1_100_054_012, "空间包内找不到该资产文件：{}");
    ErrorCode SPACE_PACKAGE_SCENE_ACTION_INVALID = new ErrorCode(1_100_054_013, "场景无可执行动作或动作不合法：{}");
    ErrorCode SPACE_PACKAGE_INSTANCE_REQUIRED = new ErrorCode(1_100_054_014, "请选择执行场景的 HA 实例");
    ErrorCode SPACE_PACKAGE_VIRTUAL_UNSUPPORTED = new ErrorCode(1_100_054_015, "虚拟实例不支持执行场景");
}
