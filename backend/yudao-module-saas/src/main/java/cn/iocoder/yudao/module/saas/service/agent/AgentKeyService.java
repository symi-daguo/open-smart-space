/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.service.agent;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentAuditPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentAuditRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentKeyCreateReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentKeyCreateRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentKeyPageReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentKeyRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentPolicyRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentPolicySaveReqVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentToolCatalogRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentToolRespVO;
import cn.iocoder.yudao.module.saas.controller.admin.agent.vo.AgentToolSaveReqVO;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentApiKeyDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentAuditDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentPolicyDO;
import cn.iocoder.yudao.module.saas.dal.dataobject.agent.AgentToolDO;
import cn.iocoder.yudao.module.saas.dal.mysql.agent.AgentApiKeyMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.agent.AgentAuditMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.agent.AgentPolicyMapper;
import cn.iocoder.yudao.module.saas.dal.mysql.agent.AgentToolMapper;
import cn.iocoder.yudao.module.saas.framework.module.ModuleRegistry;
import cn.iocoder.yudao.module.saas.service.system.ModuleService;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.saas.enums.AgentErrorCode.*;

/**
 * Agent 授权 Service
 *
 * 一个类管四件事：API Key、工具白名单、调用策略、审计查询。
 * 为什么不拆四个 Service：它们共用同一套「机器人账号」主语，且彼此没有独立的生命周期 ——
 * 拆开只会得到三个只转发 Mapper 的空壳。
 *
 * 本板块只做**管理面**：谁能配、配什么、配成什么样。
 * 真正的网关鉴权还没写，所以 verifyKey 现在只有自检脚本和一个 debug 接口在调。
 * 边界细节见 docs/stages/M7-Agent授权.md。
 */
@Service
@Validated
@Slf4j
public class AgentKeyService {

    /** 明文格式：sk- + 32 位随机 hex，共 35 字符 */
    private static final String KEY_FLAG = "sk-";
    private static final int KEY_RANDOM_BYTES = 16;
    private static final int KEY_LENGTH = KEY_FLAG.length() + KEY_RANDOM_BYTES * 2;
    /**
     * 落库的前缀长度。
     *
     * 需求原话是「前 8 位」，但 key_prefix 上有唯一索引，8 位只有 5 位 hex（约 100 万种），
     * 几千把 key 起就会撞键导致创建失败。字段本身是 VARCHAR(16)，所以存满 16 位
     * （"sk-" + 13 位 hex ≈ 52 bit），碰撞概率可以忽略，同时列表页照样只展示前 8 位。
     */
    private static final int KEY_PREFIX_LENGTH = 16;
    private static final int DEFAULT_RATE_LIMIT = 600;
    private static final int MAX_RATE_LIMIT = 60_000;
    private static final int STATUS_ENABLED = 0;
    private static final int STATUS_DISABLED = 1;
    private static final int DEFAULT_MAX_BATCH_SIZE = 100;
    private static final int MAX_BATCH_SIZE_LIMIT = 1_000;
    private static final int DEFAULT_DAILY_QUOTA = 10_000;
    private static final int MAX_DAILY_QUOTA = 1_000_000;
    private static final String IP_ALL = "*";

    private static final Pattern IPV4 = Pattern.compile("^(\\d{1,3}\\.){3}\\d{1,3}$");
    private static final Pattern IP_RULE = Pattern.compile("^(\\d{1,3}\\.){3}\\d{1,3}(/\\d{1,2})?$");

    private static final SecureRandom RANDOM = new SecureRandom();

    // ============ 审计结果码（agent_audit.result_code，网关侧约定同此） ============
    /** 0 成功 */
    private static final int AUDIT_OK = 0;
    /** 1 key 格式错 / 不存在 / 摘要不符 */
    private static final int AUDIT_KEY_INVALID = 1;
    /** 2 IP 不在白名单 */
    private static final int AUDIT_IP_DENIED = 2;
    /** 3 分钟级限流命中 */
    private static final int AUDIT_RATE_LIMITED = 3;
    /** 4 日配额用尽 */
    private static final int AUDIT_QUOTA_EXCEEDED = 4;
    /** 5 不在调用时间窗内 */
    private static final int AUDIT_OUT_OF_WINDOW = 5;
    /** 6 调用策略被停用 */
    private static final int AUDIT_POLICY_DISABLED = 6;
    /** 7 key 已停用 */
    private static final int AUDIT_KEY_DISABLED = 7;
    /** 8 key 已过期 */
    private static final int AUDIT_KEY_EXPIRED = 8;
    /** 审计里的工具名：Key 校验本身也是一次「调用」 */
    private static final String AUDIT_TOOL_VERIFY = "key.verify";

    /*
     * 限流计数落 Redis（key = apiKeyId）。
     *
     * 以前用 ConcurrentHashMap 存在进程内：重启清零，多实例各算各的，
     * 阈值等于被放大到「实例数 × 配置值」。Redis INCR + EXPIRE 让所有实例共享同一份计数。
     * 这里用「先 INCR 再补 EXPIRE」而不是 Lua：计数偶尔多留两分钟无影响，
     * 不值得为它引脚本；Redis 不可用时降级放行，避免限流组件把网关整体拖挂。
     */
    private static final String RATE_LIMIT_DAY_PREFIX = "saas:agent:rl:day:";
    private static final String RATE_LIMIT_MINUTE_PREFIX = "saas:agent:rl:min:";

    /**
     * 可选工具清单 —— 本轮写死在代码里，不建表。
     *
     * 工具是「系统能做什么」的定义，跟着代码发布走：加了新工具本来就要写新的执行逻辑，
     * 顺手在这个清单里加一行即可。建表反而要面对「清单和代码不一致」的漂移问题，
     * 以及给每个租户初始化一份清单的运维动作。
     */
    private static final List<AgentToolCatalogRespVO> TOOL_CATALOG = List.of(
            new AgentToolCatalogRespVO("device.control", "控制设备", "high",
                    "开/关设备、调光、调温等会改变现场状态的动作", true),
            new AgentToolCatalogRespVO("device.query", "查询设备", "low",
                    "查询设备列表与实时状态，只读", false),
            new AgentToolCatalogRespVO("scene.dispatch", "下发场景", "medium",
                    "执行一个已发布的场景，会批量影响多台设备", true),
            new AgentToolCatalogRespVO("project.query", "查询项目", "low",
                    "查询项目、房间等基础资料，只读", false),
            new AgentToolCatalogRespVO("customer.query", "查询客户", "low",
                    "查询客户档案（姓名/电话/项目/状态/跟进），只读；不返回备注类自由文本", false),
            new AgentToolCatalogRespVO("customer.create", "新建客户", "medium",
                    "写入一条客户档案，需带所属门店；重复客户靠姓名+电话识别", false),
            new AgentToolCatalogRespVO("customer.reception.query", "查询接待登记", "low",
                    "按关键词/状态/客户/门店查询接待登记与需求确认状态，只读；不返回备注自由文本", false),
            new AgentToolCatalogRespVO("customer.reception.create", "新建接待登记", "medium",
                    "登记到店或来电客户、预算、户型、需求与下一步跟进动作", false),
            new AgentToolCatalogRespVO("customer.reception.update", "更新接待登记", "medium",
                    "更新接待状态（0待跟进/1跟进中/2已转方案/3已成交/4已流失）与跟进信息", false),
            new AgentToolCatalogRespVO("customer.requirement.save", "保存需求确认单", "medium",
                    "保存或确认客户需求确认单（预算/户型/智能重点/必备与排除项），confirmStatus=1 视为已确认", false),
            new AgentToolCatalogRespVO("customer.requirement.planDraft", "需求单生成方案草稿", "medium",
                    "由已确认（confirmStatus=1）的需求确认单幂等生成或复用方案草稿并推进接待为已转方案；"
                            + "reused=true 表示复用已有草稿，草稿被删除时需 force=true 才重建；"
                            + "需要客户更新与方案创建权限，不自动发给客户、不冻结报价，不编造产品明细", false),
            new AgentToolCatalogRespVO("customer.journey.query", "查询客户旅程", "low",
                    "按客户编号聚合接待、需求、方案、合同、项目、售后与设备统一时间线，只读", false),
            new AgentToolCatalogRespVO("customer.context.query", "查询客户 360 上下文", "low",
                    "按客户编号/手机号/姓名一次返回客户 360：客户档案（手机号脱敏）、关联项目、接待登记"
                            + "（含语音转写正文/校对稿/摘要）、需求确认单与历史问答归档，只读；做专业问答前先调它，"
                            + "资料/标准/政策再调 kb.search", false),
            new AgentToolCatalogRespVO("customer.qa.archive", "归档客户问答", "medium",
                    "把一次专业问答（问题/回答/引用来源）归档到客户或项目，供项目负责人长期查看与溯源；"
                            + "客户用 customerId/mobile/name 任一、或仅 projectId 定位，source 固定为 mcp，返回 archiveId", false),
            new AgentToolCatalogRespVO("customer.qa.list", "查询客户问答归档", "low",
                    "按客户/项目/接待/来源/关键词查询已归档的问答记录（问题/回答/来源/引用/时间），只读", false),
            new AgentToolCatalogRespVO("stock.query", "查询库存", "low",
                    "查询库存余额与流水，只读", false),
            new AgentToolCatalogRespVO("finance.voucher", "登记收支", "high",
                    "写入一条资金流水，影响账目，建议人工确认", true),
            new AgentToolCatalogRespVO("plan.floorplan.style", "生成户型图风格", "medium",
                    "生成蓝图/手绘/暖色/深色等底图风格，可指定应用其中一个", false),
            // 下面三个是「参数供给」工具：写工具要的 id 用户记不住、模型猜不到，
            // 没有配套查询就只能反复查别的数据然后放弃（实测 3 个写工具全军覆没）。
            new AgentToolCatalogRespVO("iot.instance.query", "查询 HA 实例", "low",
                    "查询门店的 Home Assistant 实例列表（编号/名称/位置/在线状态），只读；不返回令牌与内网地址", false),
            new AgentToolCatalogRespVO("scene.query", "查询场景", "low",
                    "查询已配置的场景列表（编号/名称/分类/状态），只读；给「执行场景」提供 sceneId", false),
            new AgentToolCatalogRespVO("plan.floorplan.query", "查询户型图", "low",
                    "按方案名/项目名/方案编号查方案下的户型图（方案编号、户型图编号、名称），只读", false),
            // 知识库：品牌资料、验收标准、政策口径都在这里，业务表里查不到。
            // 只读、低风险；返回带 score，模型据此判断引用力度。
            new AgentToolCatalogRespVO("kb.search", "检索知识库", "low",
                    "按语义检索品牌知识库（文档名/章节/片段/相关度），只读；资料里没有时明确返回空，不要编", false),
            // ===== 新增业务：签到抽奖 / 核销码 / 导师评分 =====
            new AgentToolCatalogRespVO("game.query", "查询签到抽奖", "low",
                    "查询签到抽奖活动与奖品（图标名/库存/剩余），只读；不返回中奖概率，避免被反推", false),
            new AgentToolCatalogRespVO("game.draw.list", "查询中奖记录", "low",
                    "查询某个签到抽奖活动的中奖记录（奖品/用户/积分/时间），只读", false),
            new AgentToolCatalogRespVO("game.activity.create", "新建签到抽奖活动", "medium",
                    "新建一个签到抽奖活动，会自动带 8 个默认奖品；奖品调整走管理页", true),
            new AgentToolCatalogRespVO("verify.stat", "查询核销码", "low",
                    "查询核销码批次与核销统计（总数/已核销/未使用/已作废），只读；不传 batchId 返回批次列表", false),
            new AgentToolCatalogRespVO("verify.code.consume", "核销一个码", "high",
                    "核销一个核销码，不可逆；误核会让一个人失去入场资格，建议人工确认", true),
            new AgentToolCatalogRespVO("scoring.result.query", "查询评分榜单", "low",
                    "查询导师评分活动与榜单（名次/有效票/基准N/剔除数/最终分），只读；不传 eventId 返回活动列表", false),
            // 方案设计链：查产品 → 试算 → 落单 → 核成本。
            // 原来整条链是断的 —— 模型拿不到 productId，配单类工具全部无从下手。
            new AgentToolCatalogRespVO("product.query", "查询产品", "low",
                    "按名称/型号/条码/类别/品牌查产品（编号/名称/型号/单价/单位/类别名/品牌名），只读；"
                            + "配单前必须先用它拿 productId，成本价按 saas:product:cost 权限决定是否下发", false),
            new AgentToolCatalogRespVO("plan.preview", "方案试算", "low",
                    "按产品明细与折扣算价，不落库、可反复试算；返回折前总额、实收合计、优惠金额与逐行明细，"
                            + "折后单价低于最低零售价会直接报错（价格压不下去是真实的业务限制）", false),
            new AgentToolCatalogRespVO("plan.create", "新建方案", "high",
                    "生成一张正式报价单（方案 + 房间 + 明细，金额由后端重算）；"
                            + "数量或折扣填错就是错单，默认必须人工确认", true),
            new AgentToolCatalogRespVO("plan.cost.query", "查询方案成本", "low",
                    "查单个方案的成本核算（实收/成本/毛利/毛利率 + 逐行成本），只读；"
                            + "成本与毛利受配单配置的成本可见性控制", false),
            // 方案设计交付链：先拿规格 → 校验 → 一次落库 → 反向导出 → 自检。
            // 与 plan.create（扁平配单）互补：那条链只写房间名+产品，这条负责户型图/墙体/点位整套设计数据。
            new AgentToolCatalogRespVO("plan.design.schema", "获取设计文档规格", "low",
                    "返回方案设计文档的格式版本、枚举取值、逐字段的类型/单位/必填、可直接跑通的最小示例与单批上限，只读；"
                            + "写文档前先调它，不要凭记忆猜字段名与单位（坐标是原图像素、真实尺寸是米）", false),
            new AgentToolCatalogRespVO("plan.design.validate", "校验设计方案", "low",
                    "只校验不落库，返回 ERROR/WARN 问题列表（每条带 JSON 路径如 rooms[3].rectW）与统计，可反复调用；"
                            + "ok=true 才继续 plan.design.apply", false),
            new AgentToolCatalogRespVO("plan.design.apply", "一次交付整套设计", "high",
                    "一个事务内写入方案 + 户型图 + 房间 + 墙 + 开口 + 点位，返回 planId、key→id 映射与落库后自检；"
                            + "mode=create 新建 / replace 按 planNo 整方案替换（先删旧数据再重建）/ merge 按 key 合并，"
                            + "删除重建不可撤销，建议人工确认", true),
            new AgentToolCatalogRespVO("plan.design.inspect", "反向导出设计文档", "low",
                    "把库里方案读成与 apply 入参同构的文档（key 为 room-{id}/wall-{id}/item-{id}），只读；"
                            + "用于 inspect → 修改 → apply(mode=replace) 的增量修订与 round-trip 对比", false),
            new AgentToolCatalogRespVO("plan.design.verify", "端到端自检", "low",
                    "真查库并真调分享装配器逐项自检（方案存在/底图/数量与期望/房间越界/产品与设备有效性/"
                            + "点位已放置/孤儿行/传 token 时验分享脱敏），返回 PASS/FAIL/WARN，只读", false),
            new AgentToolCatalogRespVO("plan.design.share", "生成客户分享链接", "medium",
                    "为方案创建一条免登录演示链接（viewer / deck / pptx 三条地址）并写 plan_share，会对外暴露入口；"
                            + "mode 固定为演示（不下发真机），有效期由 expireDays 控制", false),
            // 分享页回执（1.0.10）：客户点开 / 确认 → 回执落到 plan_share_receipt，外部 Agent 凭这两条工具拉取
            new AgentToolCatalogRespVO("plan.share.receipt.list", "查询分享页回执", "low",
                    "查询客户在分享页提交的回执（确认方案 / 有疑问 / 想调整方案 / 预约沟通，含联系人 / 留言 / 处理状态 / 时间），只读；"
                            + "可按 planId / status（0=待处理 1=已处理）/ receiptType 过滤，默认最近 20 条、最多 50 条；联系电话中间脱敏", false),
            new AgentToolCatalogRespVO("plan.share.receipt.stats", "查询方案确认率", "low",
                    "方案确认率 = 已确认方案数 ÷ 已分享方案数 × 100%（C3 口径），另返回有效分享链接数 / 累计打开数 / "
                            + "回执总数与待处理数 / 各类型回执计数，只读；传 planId 看单方案，不传按当前账号数据范围看全店", false),
            // 产品 3D 模型：设计师本机导出的 GLB 要能进库，否则前端 3D 视图永远无模型可加载。
            // 入参是 GLB 的 base64（网关只有 JSON 通道），校验与落盘全部复用 ProductModelService。
            new AgentToolCatalogRespVO("product.model.ingest", "上传产品 3D 模型", "high",
                    "入参是 GLB 的 base64（单次上限 2MB，L2 文件 ≤500KB）；服务端校验容器/面数/体积/"
                            + "包围盒（与 expectW/H/D 毫米声明偏差 >5% 拒绝）后落盘入库，返回 fileUrl 与 bizId；"
                            + "同产品同 LOD 同内容重复上传直接返回已有记录", true),
            new AgentToolCatalogRespVO("product.model.list", "查询产品 3D 模型", "low",
                    "查询某个产品已入库的 3D 模型（LOD / 文件地址 / hash / 面数 / 包围盒 / 材质风格 / 启用状态），"
                            + "含被新版本顶掉的历史版本，status=1 为当前启用，只读", false),
            new AgentToolCatalogRespVO("customer.update", "修改客户", "medium",
                    "修改客户档案的已有字段（跟进阶段、电话、项目名、需求等），只改传入的字段；"
                            + "跨门店的客户会被拒绝", false),
            // ===== 1.0.5 补齐板块工具：原来合同/采购/售后/统计/教务只有页面，Agent 查不到 =====
            new AgentToolCatalogRespVO("contract.query", "查询合同", "low",
                    "按合同号/标题/状态/客户/项目查电子合同（编号/标题/客户/项目/金额/状态/签署时间），只读；"
                            + "不返回模板自定义字段与 PDF 文件，避免带出身份证号等隐私", false),
            new AgentToolCatalogRespVO("purchase.order.query", "查询采购单", "low",
                    "按采购单号/供应商/仓库/状态查采购单（单据头：金额/状态/预计到货/条目数），只读；"
                            + "不返回明细行，避免把采购单价当售价引用", false),
            new AgentToolCatalogRespVO("aftersale.ticket.query", "查询售后工单", "low",
                    "按工单号/联系人/状态/客户/处理人查售后工单（类型/问题摘要/状态/紧急度/处理人），只读；"
                            + "联系电话中间四位脱敏", false),
            new AgentToolCatalogRespVO("stats.overview.query", "查询经营总览", "low",
                    "返回工作台同口径指标（本月实收/成本/结余/签约/在建项目/待审采购/库存/待处理售后/设备在线）"
                            + "与 12 个月趋势，只读；按当前账号的数据范围聚合，不接受部门参数", false),
            new AgentToolCatalogRespVO("edu.course.query", "查询课程", "low",
                    "按名称/分类/等级/状态查课程（编号/课程码/名称/分类/课时/价格/状态），只读", false),
            // ===== 1.0.14 3D 空间包：查包 → 绑定提案 → 保存绑定/变换 → 绑场景 → 激活 =====
            new AgentToolCatalogRespVO("package.list", "查询空间包", "low",
                    "列出已导入的 3D 空间包（标识/版本/标题/对象/场景/模型统计），只读", false),
            new AgentToolCatalogRespVO("package.get", "查询空间包详情", "low",
                    "按包标识 + 版本读 manifest、统计与绑定概要，只读；不返回包二进制", false),
            new AgentToolCatalogRespVO("binding.propose", "绑定提案", "low",
                    "为包内对象生成候选设备与差距说明（域不匹配/多实体/名称不一致），只读，不落绑定", false),
            new AgentToolCatalogRespVO("binding.set", "保存对象绑定", "medium",
                    "把包内对象绑定到候选设备；域不匹配或版本冲突直接拒绝，绑定关系可后续解绑", true),
            new AgentToolCatalogRespVO("object.transform", "保存对象变换覆盖", "medium",
                    "更新对象位姿/缩放覆盖；未覆盖项回退 manifest 默认值（anchor=0、rot=0、scale=1）", false),
            new AgentToolCatalogRespVO("scene.bind", "绑定场景", "medium",
                    "把包内场景绑定到本地场景或 HA 原生场景实体；sceneId 与 nativeEntityId 均空表示解绑", false),
            new AgentToolCatalogRespVO("scene.activate", "激活场景", "high",
                    "执行绑定的本地场景或原生场景；虚拟实例拒绝执行；动作不合法/无可执行动作时报错", true),
            // ===== 1.0.23 Agent 全业务可写：产品 / 项目 / 获客 / 售后 / 交付 =====
            new AgentToolCatalogRespVO("product.create", "新建产品", "medium",
                    "新建一条产品档案（名称/型号/条码/单位/类别/品牌/市场价/成本价/最低零售价/介绍），返回 productId；"
                            + "条码重复或价格区间非法会拒绝", false),
            new AgentToolCatalogRespVO("project.create", "新建项目", "medium",
                    "新建项目并自动铺施工任务矩阵（门店 deptId 与项目名称必填，可关联客户/方案/模板/负责人/地址），返回 projectId；"
                            + "同门店同名项目会拒绝", false),
            new AgentToolCatalogRespVO("project.delivery.save", "保存交付清单", "medium",
                    "新建或更新项目水电交底/调试/验收/交付资料清单（标题与阶段必填，新建自动带阶段默认检查项），返回 deliveryId", false),
            new AgentToolCatalogRespVO("customer.campaign.create", "新建获客活动", "medium",
                    "登记获客活动（名称/渠道/状态/预算/线索数/备注/门店），返回 campaignId；状态与日期区间非法会拒绝", false),
            new AgentToolCatalogRespVO("aftersale.ticket.create", "新建售后工单", "medium",
                    "为已有客户新建售后工单（客户编号、售后类型、问题描述必填，可带项目/联系人/电话/地址/紧急度），返回 ticketId", false),
            // ===== 1.0.15 Agent 全板块指南 =====
            new AgentToolCatalogRespVO("workspace.guide", "获取 Agent 全板块指南", "low",
                    "返回平台各板块的工具与标准工作流，以及 3D 空间包导入后的接管步骤、handoff 字段、墙体/壳层规则与升级路径；只读，新接入的 Agent 先调用一次", false));

    private static final Map<String, AgentToolCatalogRespVO> TOOL_CATALOG_MAP = toMap(TOOL_CATALOG);

    @Resource
    private ModuleService moduleService;

    @Resource
    private AgentApiKeyMapper apiKeyMapper;
    @Resource
    private AgentToolMapper toolMapper;
    @Resource
    private AgentPolicyMapper policyMapper;
    @Resource
    private AgentAuditMapper auditMapper;
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    // ==================== API Key ====================

    /**
     * 生成 key：明文只在这一刻存在
     *
     * 落库的是 key_prefix（前 16 位）+ key_hash（SHA-256），明文随响应返回后即丢弃。
     * 所以「丢了怎么办」的答案永远是「重新生成一把」，不存在找回。
     */
    @Transactional(rollbackFor = Exception.class)
    public AgentKeyCreateRespVO createKey(AgentKeyCreateReqVO reqVO) {
        if (reqVO.getRobotUserId() == null) {
            throw exception(AGENT_KEY_ROBOT_REQUIRED);
        }
        if (reqVO.getExpiresAt() != null && reqVO.getExpiresAt().isBefore(LocalDateTime.now())) {
            // 建出来就是过期状态，管理员会以为系统没生效
            throw exception(AGENT_KEY_EXPIRE_INVALID);
        }
        validateIpWhitelist(reqVO.getIpWhitelist());
        int rateLimit = reqVO.getRateLimit() == null ? DEFAULT_RATE_LIMIT : reqVO.getRateLimit();
        if (rateLimit < 1 || rateLimit > MAX_RATE_LIMIT) {
            throw exception(AGENT_KEY_RATE_INVALID);
        }

        byte[] randomBytes = new byte[KEY_RANDOM_BYTES];
        RANDOM.nextBytes(randomBytes);
        String plainKey = KEY_FLAG + HexFormat.of().formatHex(randomBytes);

        AgentApiKeyDO key = new AgentApiKeyDO();
        key.setRobotUserId(reqVO.getRobotUserId());
        key.setKeyPrefix(plainKey.substring(0, KEY_PREFIX_LENGTH));
        key.setKeyHash(sha256Hex(plainKey));
        key.setName(StrUtil.blankToDefault(reqVO.getName(), plainKey.substring(0, 8)));
        key.setExpiresAt(reqVO.getExpiresAt());
        key.setIpWhitelist(StrUtil.trimToNull(reqVO.getIpWhitelist()));
        key.setRateLimit(rateLimit);
        key.setStatus(STATUS_ENABLED);
        apiKeyMapper.insert(key);

        AgentKeyCreateRespVO resp = new AgentKeyCreateRespVO();
        resp.setId(key.getId());
        resp.setPlainKey(plainKey);
        resp.setKeyPrefix(maskPrefix(key.getKeyPrefix()));
        resp.setName(key.getName());
        resp.setExpiresAt(key.getExpiresAt());
        return resp;
    }

    public PageResult<AgentKeyRespVO> getKeyPage(AgentKeyPageReqVO reqVO) {
        PageResult<AgentApiKeyDO> page = apiKeyMapper.selectPage(reqVO);
        List<AgentKeyRespVO> list = BeanUtils.toBean(page.getList(), AgentKeyRespVO.class);
        LocalDateTime now = LocalDateTime.now();
        for (int i = 0; i < page.getList().size(); i++) {
            AgentApiKeyDO key = page.getList().get(i);
            AgentKeyRespVO vo = list.get(i);
            vo.setKeyPrefix(maskPrefix(key.getKeyPrefix()));
            vo.setExpired(key.getExpiresAt() != null && key.getExpiresAt().isBefore(now));
        }
        return new PageResult<>(list, page.getTotal());
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateKeyStatus(Long id, Integer status) {
        if (status == null || (status != STATUS_ENABLED && status != STATUS_DISABLED)) {
            throw exception(AGENT_KEY_STATUS_INVALID);
        }
        if (id == null || apiKeyMapper.selectById(id) == null) {
            throw exception(AGENT_KEY_NOT_EXISTS);
        }
        AgentApiKeyDO updateObj = new AgentApiKeyDO();
        updateObj.setId(id);
        updateObj.setStatus(status);
        apiKeyMapper.updateById(updateObj);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteKey(Long id) {
        if (id == null || apiKeyMapper.selectById(id) == null) {
            throw exception(AGENT_KEY_NOT_EXISTS);
        }
        apiKeyMapper.deleteById(id);
    }

    /**
     * 校验明文 key，成功返回机器人账号编号，失败返回 null
     *
     * 管理面自检入口。真正的工具调用走 AgentGatewayService，那边调 authenticate()
     * 拿到 key 实体后自己写带工具名的审计，不会经过这里。
     */
    public Long verifyKey(String plainKey, String ip) {
        long start = System.currentTimeMillis();
        AgentAuthResult result = authenticate(plainKey, ip);
        AgentApiKeyDO key = result.getKey();
        writeAudit(key == null ? null : key.getId(),
                key == null ? null : key.getTenantId(),
                AUDIT_TOOL_VERIFY,
                StrUtil.isBlank(result.getAuditPrefix()) ? null : "key:" + sha256Hex(result.getAuditPrefix()),
                null, ip, result.getDenyCode(), start);
        return result.isOk() ? key.getRobotUserId() : null;
    }

    /**
     * 鉴权 + 策略校验，**不写审计** —— 由调用方决定用什么工具名落日志。
     *
     * 拆出来是因为审计的 tool_name / params_digest / biz_id 只有调用方知道：
     * 校验和查询时是 "key.verify"，网关执行时是 "device.control" 加被控设备 id。
     * 如果鉴权内部自己写审计，网关就必然落下一条 key.verify 的噪声记录。
     *
     * 流程：前缀定位（走唯一索引，1 行）→ SHA-256 比对（定长常量时间比较）
     *      → 状态 → 过期 → IP 白名单 → 调用策略（停用 / 时间窗）→ 日配额 → 分钟级限流。
     *
     * 失败一律不区分原因：调用方拿到「过期了」和「不存在」的区别，
     * 就等于拿到了一个一个试 key 的探测口子。失败原因写进 agent_audit，管理面自己看。
     *
     * 三个计数器的 key 都是 **apiKeyId** 而不是 IP：
     * 同一个 Agent 换 IP 调用照样要限；反过来同一台机器上的两个 Agent 不该互相影响。
     */
    public AgentAuthResult authenticate(String plainKey, String ip) {
        if (StrUtil.isBlank(plainKey) || plainKey.length() != KEY_LENGTH
                || !plainKey.startsWith(KEY_FLAG)) {
            // 格式就不对，别把整串明文塞进审计（可能是一段被误贴的密钥）
            return AgentAuthResult.denied(null, StrUtil.maxLength(plainKey, 16), AUDIT_KEY_INVALID);
        }
        String keyPrefix = plainKey.substring(0, KEY_PREFIX_LENGTH);
        /*
         * key 查询必须忽略租户：网关是机器调用，请求头可能没带 tenant-id（带了还可能写错）。
         * 以前直接 selectByKeyPrefix 会走租户拦截器，tenantId 为空时 NPE → 500。
         * key 的归属由它自己决定（前缀全局唯一），查出后再把租户设进上下文供后续策略查询使用。
         */
        AgentApiKeyDO key = selectKeyIgnoringTenant(keyPrefix);
        if (key == null) {
            return AgentAuthResult.denied(null, keyPrefix, AUDIT_KEY_INVALID);
        }
        // 用 MessageDigest.isEqual 而不是 equals：比较耗时不随「共同前缀长度」变化
        if (!MessageDigest.isEqual(
                key.getKeyHash().getBytes(StandardCharsets.UTF_8),
                sha256Hex(plainKey).getBytes(StandardCharsets.UTF_8))) {
            return AgentAuthResult.denied(key, keyPrefix, AUDIT_KEY_INVALID);
        }
        /*
         * 后续 checkPolicy 查 agent_policy 也走租户拦截器，所以先在「请求没带租户」时
         * 临时补上 key 自己的租户；结束时还原，避免污染调用方线程上下文。
         */
        Long previousTenantId = TenantContextHolder.getTenantId();
        boolean fillTenant = previousTenantId == null;
        if (fillTenant) {
            TenantContextHolder.setTenantId(key.getTenantId());
        }
        try {
            if (!Integer.valueOf(STATUS_ENABLED).equals(key.getStatus())) {
                return AgentAuthResult.denied(key, keyPrefix, AUDIT_KEY_DISABLED);
            }
            if (key.getExpiresAt() != null && key.getExpiresAt().isBefore(LocalDateTime.now())) {
                return AgentAuthResult.denied(key, keyPrefix, AUDIT_KEY_EXPIRED);
            }
            if (!ipAllowed(key.getIpWhitelist(), ip)) {
                return AgentAuthResult.denied(key, keyPrefix, AUDIT_IP_DENIED);
            }
            // 策略与配额：rate_limit / daily_quota / time_window 以前只入库、从不检查，
            // 等于这三个字段是装饰 —— 管理员以为限住了，实际拦不住任何调用
            Integer denyCode = checkPolicy(key);
            if (denyCode != null) {
                return AgentAuthResult.denied(key, keyPrefix, denyCode);
            }
        } finally {
            if (fillTenant) {
                TenantContextHolder.setTenantId(previousTenantId);
            }
        }
        touchLastUsed(key);
        return AgentAuthResult.allowed(key, keyPrefix);
    }

    /** 按 key 前缀查库，显式忽略租户（key 前缀全局唯一，租户由 key 自己携带） */
    private AgentApiKeyDO selectKeyIgnoringTenant(String keyPrefix) {
        boolean previousIgnore = TenantContextHolder.isIgnore();
        TenantContextHolder.setIgnore(true);
        try {
            return apiKeyMapper.selectByKeyPrefix(keyPrefix);
        } finally {
            TenantContextHolder.setIgnore(previousIgnore);
        }
    }

    /** 单批上限：网关据此拦住「一次提交 5000 条设备控制」这种请求 */
    public int getMaxBatchSize(Long robotUserId) {
        AgentPolicyDO policy = policyMapper.selectByRobotUserId(robotUserId);
        return policy != null && policy.getMaxBatchSize() != null
                ? policy.getMaxBatchSize() : DEFAULT_MAX_BATCH_SIZE;
    }

    /**
     * 鉴权结果。denyCode == AUDIT_OK 才算通过。
     *
     * 为什么不用「key == null」判断成败：失败时也要带上 key 实体，
     * 否则写审计拿不到 apiKeyId，会出现「有 key 但鉴权失败」的记录查不到是谁。
     * 曾经用 key != null 判成败，导致哈希不匹配/停用/过期/超配额全部被判成通过
     * （key 实体是查出来的，非空）—— 只有「前缀完全不存在」才能拦住。
     */
    @Getter
    public static class AgentAuthResult {

        private final AgentApiKeyDO key;
        private final String auditPrefix;
        private final int denyCode;
        private final boolean ok;

        private AgentAuthResult(AgentApiKeyDO key, String auditPrefix, int denyCode) {
            this.key = key;
            this.auditPrefix = auditPrefix;
            this.denyCode = denyCode;
            this.ok = denyCode == AUDIT_OK;
        }

        static AgentAuthResult allowed(AgentApiKeyDO key, String auditPrefix) {
            return new AgentAuthResult(key, auditPrefix, AUDIT_OK);
        }

        static AgentAuthResult denied(AgentApiKeyDO key, String auditPrefix, int denyCode) {
            return new AgentAuthResult(key, auditPrefix, denyCode);
        }

        public boolean isOk() {
            return ok;
        }
    }

    /**
     * 跑调用策略，返回 null 表示放行，否则返回用于审计的拒绝码
     *
     * 顺序刻意是「策略 → 日配额 → 分钟限流」：前两个是拒绝，不该消耗配额；
     * 计数只在真正放行时 +1，避免被拒绝的请求把窗口撑满。
     */
    private Integer checkPolicy(AgentApiKeyDO key) {
        AgentPolicyDO policy = policyMapper.selectByRobotUserId(key.getRobotUserId());
        if (policy != null) {
            if (Integer.valueOf(STATUS_DISABLED).equals(policy.getStatus())) {
                return AUDIT_POLICY_DISABLED;
            }
            if (!inTimeWindow(policy.getTimeWindow())) {
                return AUDIT_OUT_OF_WINDOW;
            }
        }
        int dailyQuota = policy != null && policy.getDailyQuota() != null
                ? policy.getDailyQuota() : DEFAULT_DAILY_QUOTA;
        if (!tryAcquireDaily(key.getId(), dailyQuota)) {
            return AUDIT_QUOTA_EXCEEDED;
        }
        int rateLimit = key.getRateLimit() == null ? DEFAULT_RATE_LIMIT : key.getRateLimit();
        if (!tryAcquireMinute(key.getId(), rateLimit)) {
            return AUDIT_RATE_LIMITED;
        }
        return null;
    }

    /**
     * 时间窗判定："09:00-18:00"，为空 = 全天
     *
     * 支持跨零点（"22:00-06:00"）。写坏了（格式不对）按「全天放行」处理并记日志：
     * 一个手误不该让线上 Agent 整体停摆 —— 让它在审计里可见，比静默锁死更好排查。
     */
    private boolean inTimeWindow(String timeWindow) {
        if (StrUtil.isBlank(timeWindow)) {
            return true;
        }
        // 同时容忍半角/全角/波浪号三种常见写法
        String normalized = timeWindow.trim()
                .replace('～', '-').replace('~', '-').replace('—', '-');
        int dash = normalized.indexOf('-');
        if (dash <= 0 || dash == normalized.length() - 1) {
            log.warn("[inTimeWindow][时间窗格式无法解析：{}，按全天放行]", timeWindow);
            return true;
        }
        try {
            LocalTime from = LocalTime.parse(normalized.substring(0, dash).trim());
            LocalTime to = LocalTime.parse(normalized.substring(dash + 1).trim());
            LocalTime now = LocalTime.now();
            if (from.equals(to)) {
                return true; // 起止相同视为不限制
            }
            return from.isBefore(to)
                    ? !now.isBefore(from) && !now.isAfter(to)
                    : !now.isBefore(from) || !now.isAfter(to);
        } catch (Exception e) {
            log.warn("[inTimeWindow][时间窗格式无法解析：{}，按全天放行]", timeWindow);
            return true;
        }
    }

    /** 日配额：跨天自动归零（key 里带日期，EXPIRE 兜底清理） */
    private boolean tryAcquireDaily(Long keyId, int quota) {
        return incrementWithinLimit(RATE_LIMIT_DAY_PREFIX + keyId + ":" + LocalDate.now(),
                Duration.ofDays(2), quota);
    }

    /** 分钟级限流：同一个 key 一分钟内最多 rateLimit 次 */
    private boolean tryAcquireMinute(Long keyId, int rateLimit) {
        long minute = System.currentTimeMillis() / 60_000L;
        return incrementWithinLimit(RATE_LIMIT_MINUTE_PREFIX + keyId + ":" + minute,
                Duration.ofMinutes(2), rateLimit);
    }

    /**
     * Redis 原子自增并判断是否超限。
     *
     * <p>Redis 故障时返回 true（放行）：限流是保护措施，不是业务前置条件；
     * 让它把「Redis 抖动」放大成「网关全挂」不划算，异常会打 warn 供监控发现。
     */
    private boolean incrementWithinLimit(String key, Duration ttl, int limit) {
        try {
            Long count = stringRedisTemplate.opsForValue().increment(key);
            if (count != null && count == 1L) {
                stringRedisTemplate.expire(key, ttl);
            }
            return count == null || count <= limit;
        } catch (RuntimeException e) {
            log.warn("[incrementWithinLimit][Redis 不可用，限流降级放行 key={}]", key, e);
            return true;
        }
    }

    // ==================== 工具授权 ====================

    public List<AgentToolRespVO> getToolList(Long robotUserId) {
        if (robotUserId == null) {
            return new ArrayList<>();
        }
        List<AgentToolDO> rows = toolMapper.selectListByRobotUserId(robotUserId);
        List<AgentToolRespVO> list = BeanUtils.toBean(rows, AgentToolRespVO.class);
        for (int i = 0; i < rows.size(); i++) {
            fillCatalog(list.get(i), rows.get(i).getToolName());
        }
        return list;
    }

    public List<AgentToolCatalogRespVO> getToolCatalog() {
        Set<String> disabledModules = moduleService.getDisabledCodes();
        List<AgentToolCatalogRespVO> result = new ArrayList<>(TOOL_CATALOG.size());
        for (AgentToolCatalogRespVO item : TOOL_CATALOG) {
            AgentToolCatalogRespVO vo = item.copy();
            String module = ModuleRegistry.moduleOfTool(item.getToolName());
            vo.setModule(module);
            vo.setModuleName(ModuleRegistry.nameOf(module));
            // 没有归属的工具视为始终可用；有归属的按租户开关判断
            vo.setModuleEnabled(module == null || !disabledModules.contains(module));
            result.add(vo);
        }
        return result;
    }

    /**
     * 整体覆盖保存：先按 robotUserId 全删，再批量插当前这一份。
     *
     * 逻辑删除 + 部分唯一索引 (robot_user_id, tool_name) WHERE deleted = 0，
     * 所以「删完再插同名工具」不会撞键，不需要逐条 upsert 的分支。
     */
    @Transactional(rollbackFor = Exception.class)
    public void saveTools(AgentToolSaveReqVO reqVO) {
        if (reqVO.getRobotUserId() == null) {
            throw exception(AGENT_TOOL_ROBOT_REQUIRED);
        }
        if (CollUtil.isEmpty(reqVO.getTools())) {
            throw invalidParamException("至少提交一个工具；要全部禁用请提交 enabled=false 的行");
        }
        Set<String> seen = new HashSet<>();
        List<AgentToolDO> rows = new ArrayList<>(reqVO.getTools().size());
        for (AgentToolSaveReqVO.Item item : reqVO.getTools()) {
            String toolName = StrUtil.trim(item.getToolName());
            if (!TOOL_CATALOG_MAP.containsKey(toolName)) {
                throw exception(AGENT_TOOL_NAME_INVALID, toolName);
            }
            if (!seen.add(toolName)) {
                throw exception(AGENT_TOOL_NAME_DUPLICATE, toolName);
            }
            AgentToolDO row = new AgentToolDO();
            row.setRobotUserId(reqVO.getRobotUserId());
            row.setToolName(toolName);
            // 不传 enabled 按「允许」处理：前端开关面板默认就是开
            row.setEnabled(item.getEnabled() == null || item.getEnabled());
            row.setNeedConfirm(Boolean.TRUE.equals(item.getNeedConfirm()));
            rows.add(row);
        }
        toolMapper.deleteByRobotUserId(reqVO.getRobotUserId());
        toolMapper.insertBatch(rows);
    }

    // ==================== 调用策略 ====================

    /** 没配过就返回默认值，不报错 —— 策略是「可选约束」，缺省不应该挡住页面 */
    public AgentPolicyRespVO getPolicy(Long robotUserId) {
        AgentPolicyRespVO resp = new AgentPolicyRespVO();
        resp.setRobotUserId(robotUserId);
        resp.setConfigured(false);
        resp.setMaxBatchSize(DEFAULT_MAX_BATCH_SIZE);
        resp.setDailyQuota(DEFAULT_DAILY_QUOTA);
        resp.setStatus(STATUS_ENABLED);
        if (robotUserId == null) {
            return resp;
        }
        AgentPolicyDO policy = policyMapper.selectByRobotUserId(robotUserId);
        if (policy == null) {
            return resp;
        }
        resp.setId(policy.getId());
        resp.setConfigured(true);
        resp.setTimeWindow(policy.getTimeWindow());
        resp.setMaxBatchSize(policy.getMaxBatchSize() == null
                ? DEFAULT_MAX_BATCH_SIZE : policy.getMaxBatchSize());
        resp.setDailyQuota(policy.getDailyQuota() == null
                ? DEFAULT_DAILY_QUOTA : policy.getDailyQuota());
        resp.setStatus(policy.getStatus() == null ? STATUS_ENABLED : policy.getStatus());
        return resp;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long savePolicy(AgentPolicySaveReqVO reqVO) {
        if (reqVO.getRobotUserId() == null) {
            throw exception(AGENT_POLICY_ROBOT_REQUIRED);
        }
        int maxBatchSize = reqVO.getMaxBatchSize() == null
                ? DEFAULT_MAX_BATCH_SIZE : reqVO.getMaxBatchSize();
        if (maxBatchSize < 1 || maxBatchSize > MAX_BATCH_SIZE_LIMIT) {
            throw exception(AGENT_POLICY_MAX_BATCH_INVALID);
        }
        int dailyQuota = reqVO.getDailyQuota() == null ? DEFAULT_DAILY_QUOTA : reqVO.getDailyQuota();
        if (dailyQuota < 1 || dailyQuota > MAX_DAILY_QUOTA) {
            throw exception(AGENT_POLICY_QUOTA_INVALID);
        }
        int status = reqVO.getStatus() == null ? STATUS_ENABLED : reqVO.getStatus();
        if (status != STATUS_ENABLED && status != STATUS_DISABLED) {
            throw exception(AGENT_POLICY_STATUS_INVALID);
        }

        AgentPolicyDO existing = policyMapper.selectByRobotUserId(reqVO.getRobotUserId());
        AgentPolicyDO policy = new AgentPolicyDO();
        policy.setRobotUserId(reqVO.getRobotUserId());
        policy.setTimeWindow(StrUtil.trimToNull(reqVO.getTimeWindow()));
        policy.setMaxBatchSize(maxBatchSize);
        policy.setDailyQuota(dailyQuota);
        policy.setStatus(status);
        if (existing == null) {
            policyMapper.insert(policy);
            return policy.getId();
        }
        policy.setId(existing.getId());
        // time_window 用 set 而不是靠实体字段：MP 默认 NOT_NULL 策略会把 null 剔出 SET，
        // 那样「把时间窗清空」永远清不掉。
        //
        // 但实体里必须把 timeWindow 置空：update(entity, wrapper) 会把实体的非 null 字段
        // 和 wrapper 的 set 合并成一条 SQL，两边都有就会变成
        //   UPDATE ... time_window = ?, ..., time_window = ?
        // PostgreSQL 直接报 multiple assignments to same column（踩过，500）。
        String timeWindow = StrUtil.trimToNull(reqVO.getTimeWindow());
        policy.setTimeWindow(null);
        policyMapper.update(policy, new LambdaUpdateWrapper<AgentPolicyDO>()
                .eq(AgentPolicyDO::getId, existing.getId())
                .set(AgentPolicyDO::getTimeWindow, timeWindow));
        return existing.getId();
    }

    // ==================== 审计日志（只读） ====================

    public PageResult<AgentAuditRespVO> getAuditPage(AgentAuditPageReqVO reqVO) {
        if (reqVO.getStartTime() != null && reqVO.getEndTime() != null
                && reqVO.getStartTime().isAfter(reqVO.getEndTime())) {
            throw exception(AGENT_AUDIT_TIME_RANGE_INVALID);
        }
        PageResult<AgentAuditDO> page = auditMapper.selectPage(reqVO);
        List<AgentAuditRespVO> list = BeanUtils.toBean(page.getList(), AgentAuditRespVO.class);

        // keyName 批量补一次，不做 N+1
        Set<Long> keyIds = new HashSet<>();
        page.getList().forEach(item -> {
            if (item.getApiKeyId() != null) {
                keyIds.add(item.getApiKeyId());
            }
        });
        Map<Long, String> keyNames = new HashMap<>();
        if (!keyIds.isEmpty()) {
            List<AgentApiKeyDO> keys = apiKeyMapper.selectBatchIds(keyIds);
            if (CollUtil.isNotEmpty(keys)) {
                keys.forEach(key -> keyNames.put(key.getId(), key.getName()));
            }
        }
        for (int i = 0; i < page.getList().size(); i++) {
            Long apiKeyId = page.getList().get(i).getApiKeyId();
            list.get(i).setKeyName(apiKeyId == null ? null : keyNames.get(apiKeyId));
        }
        return new PageResult<>(list, page.getTotal());
    }

    // ==================== 内部工具 ====================

    /**
     * 写一条审计（每次 Key 校验 / 每次工具调用一条，成功与失败都写）
     *
     * 四条刻意的约束：
     *   1. **绝不写明文 key 或明文参数**：paramsDigest 由调用方传入已哈希的摘要；
     *   2. **失败不影响业务结果**：审计是旁路，insert 挂了只 warn —— 不能因为日志表
     *      写不进去就把本来合法的调用打回去（和 touchLastUsed 一个道理）；
     *   3. **补租户上下文**：网关侧调用可能没有 tenant，而 agent_audit.tenant_id 是 NOT NULL；
     *   4. **toolName / paramsDigest / bizId 全部参数化**：网关要按真实工具名落库，
     *      不能所有记录都叫 key.verify，否则出事时查不出「动的是哪台设备」。
     */
    public void writeAudit(Long apiKeyId, Long tenantId, String toolName, String paramsDigest,
                            Long bizId, String ip, int resultCode, long startMillis) {
        Long previousTenantId = TenantContextHolder.getTenantId();
        boolean resetTenant = TenantContextHolder.getTenantId() == null && tenantId != null;
        try {
            if (resetTenant) {
                TenantContextHolder.setTenantId(tenantId);
            }
            AgentAuditDO audit = new AgentAuditDO();
            audit.setApiKeyId(apiKeyId);
            audit.setToolName(StrUtil.blankToDefault(toolName, AUDIT_TOOL_VERIFY));
            audit.setParamsDigest(StrUtil.maxLength(paramsDigest, 512));
            audit.setBizId(bizId);
            audit.setResultCode(resultCode);
            audit.setCostMs((int) Math.min(Integer.MAX_VALUE, System.currentTimeMillis() - startMillis));
            audit.setIp(StrUtil.maxLength(ip, 64));
            audit.setCreateTime(LocalDateTime.now());
            auditMapper.insert(audit);
        } catch (Exception e) {
            log.warn("[writeAudit][key({}) tool({}) 写审计失败（resultCode={}），不影响本次调用]",
                    apiKeyId, toolName, resultCode, e);
        } finally {
            if (resetTenant) {
                TenantContextHolder.clear();
            }
        }
    }

    /** 供网关复用：入参规范化 JSON 的 SHA-256（不含明文参数） */
    public static String digestOf(String normalizedParams) {
        return StrUtil.isBlank(normalizedParams) ? null : "sha256:" + sha256Hex(normalizedParams);
    }

    public static String sha256Of(String value) {
        return sha256Hex(value);
    }

    /**
     * 异步刷新 last_used_at
     *
     * 为什么不阻塞：last_used_at 是观察数据，不是鉴权依据。
     * 让它拖慢每一次鉴权、或者让一次写失败把调用打回去，都不划算。
     * 异步线程没有租户上下文，这里手动补上，否则租户拦截器会拿不到 tenantId。
     */
    private void touchLastUsed(AgentApiKeyDO key) {
        CompletableFuture.runAsync(() -> {
            try {
                TenantContextHolder.setTenantId(key.getTenantId());
                apiKeyMapper.update(null, new LambdaUpdateWrapper<AgentApiKeyDO>()
                        .eq(AgentApiKeyDO::getId, key.getId())
                        .set(AgentApiKeyDO::getLastUsedAt, LocalDateTime.now()));
            } catch (Exception e) {
                log.warn("[touchLastUsed][key({}) 更新 last_used_at 失败，不影响本次校验]", key.getId(), e);
            } finally {
                TenantContextHolder.clear();
            }
        });
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            // JVM 必然支持 SHA-256，真走到这里说明运行环境被裁剪了，直接失败好过静默降级
            throw new IllegalStateException("当前 JVM 不支持 SHA-256", e);
        }
    }

    private static void validateIpWhitelist(String whitelist) {
        if (StrUtil.isBlank(whitelist)) {
            return;
        }
        for (String raw : whitelist.split(",")) {
            String rule = StrUtil.trim(raw);
            if (IP_ALL.equals(rule)) {
                continue;
            }
            if (!IP_RULE.matcher(rule).matches()) {
                throw exception(AGENT_KEY_IP_INVALID, rule);
            }
            int slash = rule.indexOf('/');
            if (slash > 0 && Integer.parseInt(rule.substring(slash + 1)) > 32) {
                throw exception(AGENT_KEY_IP_INVALID, rule);
            }
        }
    }

    private static boolean ipAllowed(String whitelist, String ip) {
        if (StrUtil.isBlank(whitelist) || IP_ALL.equals(StrUtil.trim(whitelist))) {
            return true;
        }
        // 配了白名单却拿不到调用方 IP：宁可拒绝。放行等于白名单形同虚设
        if (StrUtil.isBlank(ip)) {
            return false;
        }
        String clientIp = StrUtil.trim(ip);
        for (String raw : whitelist.split(",")) {
            String rule = StrUtil.trim(raw);
            if (IP_ALL.equals(rule) || rule.equals(clientIp)) {
                return true;
            }
            if (rule.indexOf('/') > 0 && ipInCidr(clientIp, rule)) {
                return true;
            }
        }
        return false;
    }

    private static boolean ipInCidr(String ip, String cidr) {
        try {
            if (!IPV4.matcher(ip).matches()) {
                return false;
            }
            String[] parts = cidr.split("/");
            byte[] client = InetAddress.getByName(ip).getAddress();
            byte[] network = InetAddress.getByName(parts[0]).getAddress();
            int bits = Integer.parseInt(parts[1]);
            if (client.length != network.length || bits < 0 || bits > client.length * 8) {
                return false;
            }
            int full = bits / 8;
            for (int i = 0; i < full; i++) {
                if (client[i] != network[i]) {
                    return false;
                }
            }
            if (bits % 8 == 0) {
                return true;
            }
            int mask = 0xFF << (8 - bits % 8);
            return (client[full] & 0xFF & mask) == (network[full] & 0xFF & mask);
        } catch (Exception e) {
            // 白名单里存了脏数据（有人手改库）—— 当作不匹配，不要让校验链路抛异常
            return false;
        }
    }

    /** 展示用前缀：前 8 位 + ****（前 8 位足够人眼区分，剩下的不给人看） */
    private static String maskPrefix(String keyPrefix) {
        if (StrUtil.isBlank(keyPrefix)) {
            return "****";
        }
        return keyPrefix.substring(0, Math.min(8, keyPrefix.length())) + "****";
    }

    private static void fillCatalog(AgentToolRespVO vo, String toolName) {
        AgentToolCatalogRespVO catalog = TOOL_CATALOG_MAP.get(toolName);
        if (catalog == null) {
            // 清单里删掉的工具，库里可能还剩行：只在页面上标「已下线」，不主动清数据
            vo.setLabel(toolName + "（已下线）");
            vo.setRiskLevel("high");
            vo.setDescription("该工具已不在可选清单里，未来网关会直接拒绝调用");
            return;
        }
        vo.setLabel(catalog.getLabel());
        vo.setRiskLevel(catalog.getRiskLevel());
        vo.setDescription(catalog.getDescription());
    }

    private static Map<String, AgentToolCatalogRespVO> toMap(List<AgentToolCatalogRespVO> catalog) {
        Map<String, AgentToolCatalogRespVO> map = new HashMap<>();
        catalog.forEach(item -> map.put(item.getToolName(), item));
        return map;
    }

}
