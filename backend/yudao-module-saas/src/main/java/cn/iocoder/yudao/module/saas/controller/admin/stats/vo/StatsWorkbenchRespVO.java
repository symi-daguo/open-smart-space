/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stats.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 工作台合并视图 Response VO
 *
 * 与 {@link StatsDashboardRespVO} 的分工：
 *   · dashboard 是「详细统计页」，11 个数字 + 近 6 个月趋势，回答「这个月赚了多少」
 *   · 本类是「一屏看完今天该干什么」，回答「今天先干哪件事」
 * 所以两边的口径刻意保持一致（收入凭证、售后未完结、采购待审核都复用同一套 WHERE），
 * 但不共用 VO —— 一个页面的字段增删不该牵动另一个页面。
 *
 * 【算不出来的块一律返回 null，不返回 0】
 * 0 是「确实是零」，null 是「没有数据源 / 算不出来」，前端显示「—」。
 * 编一个 0 出来会让老板以为「今天真的一分钱没回」，这是最坏的结果。
 */
@Schema(description = "管理后台 - 工作台合并视图 Response VO")
@Data
public class StatsWorkbenchRespVO {

    @Schema(description = "今日指标（含与昨日的对比）")
    private Today today;

    @Schema(description = "本月指标")
    private Month month;

    @Schema(description = "待办漏斗（跟时间无关，挂着就该被处理）")
    private Pipeline pipeline;

    @Schema(description = "近 30 天营收与回款双线（按日，缺日补 0）")
    private List<TrendPoint> trend;

    @Schema(description = "产品品类销售占比（近 90 天，按已签约方案明细汇总）")
    private List<CategorySlice> category;

    @Schema(description = "在建项目 Top 10（按签约金额倒序）")
    private List<ProjectRow> projects;

    @Schema(description = "需要关注的告警，最多 5 条")
    private List<Alert> alerts;

    /**
     * 当前项目（首屏主卡）
     *
     * 选取规则：当前登录人为项目经理的在建项目优先；否则取数据范围内 planEndDate 最近的在建项目。
     * 没有在建项目时为 null，前端显示紧凑空态，不伪造项目。
     */
    @Schema(description = "当前项目；无在建项目时为 null", nullable = true)
    private CurrentProject currentProject;

    /**
     * 账号配置提示（v1.1.2）：当前登录人未挂部门时给出可读提示，前端在工作台顶部展示。
     * 为空表示无需提示。不改变数据范围，也不抛 500。
     */
    @Schema(description = "账号配置提示；无需提示时为 null", nullable = true)
    private String warning;

    // ==================== 今日 ====================

    /**
     * 今日指标
     *
     * 四个数都带「昨日同口径」的对比值 + 增长率：
     * 单看「今日 3 个新客户」说明不了什么，跟昨天比才知道今天是不是在干活。
     * 增长率在上期为 0 时是 null（从 0 涨到 100 是无穷大，给任何数字都是编的）。
     */
    @Schema(description = "工作台 - 今日指标")
    @Data
    public static class Today {

        @Schema(description = "今日新增客户数（crm_customer 今日创建）", example = "3")
        private Long newCustomers;

        @Schema(description = "昨日新增客户数", example = "5")
        private Long newCustomersPrev;

        @Schema(description = "新增客户环比（%，1 位小数；昨日为 0 时是 null）", example = "-40.0")
        private BigDecimal newCustomerRate;

        @Schema(description = "今日成交额 = 今日签约项目对应方案的折后总额（prj_project.sign_time）",
                example = "128000.00")
        private BigDecimal dealAmount;

        @Schema(description = "昨日成交额", example = "96000.00")
        private BigDecimal dealAmountPrev;

        @Schema(description = "成交额环比（%）", example = "33.3")
        private BigDecimal dealAmountRate;

        @Schema(description = "今日回款 = 今日收入凭证里 income_type = 回款 的合计", example = "50000.00")
        private BigDecimal receiptAmount;

        @Schema(description = "昨日回款", example = "0.00")
        private BigDecimal receiptAmountPrev;

        @Schema(description = "回款环比（%）", example = "null")
        private BigDecimal receiptRate;

        @Schema(description = "今日新增工单数（crm_aftersale 今日创建）", example = "2")
        private Long newTickets;

        @Schema(description = "昨日新增工单数", example = "4")
        private Long newTicketsPrev;

        @Schema(description = "工单环比（%）", example = "-50.0")
        private BigDecimal newTicketRate;
    }

    // ==================== 本月 ====================

    @Schema(description = "工作台 - 本月指标")
    @Data
    public static class Month {

        @Schema(description = "本月签约额（prj_project.sign_time 落在本月，金额取 plan_main.final_amount）",
                example = "386000.00")
        private BigDecimal signAmount;

        @Schema(description = "本月回款", example = "210000.00")
        private BigDecimal receiptAmount;

        /**
         * 本月目标完成率，**当前恒为 null**
         *
         * 原因：库里没有任何「销售目标」表（grep 过全部 *.sql，没有 target / goal 之类的表），
         * 目标值只能靠人拍脑袋填。凭空按「本月签约额 × 1.2」编一个分母，
         * 老板会把它当成真目标去追，比不显示危害大得多。
         * 等以后有 prd_sales_target 之类的表，这里再补一条 SQL 即可，VO 结构不用改。
         */
        @Schema(description = "本月目标完成率（%）；没有目标表，恒为 null，前端显示「—」",
                example = "null", nullable = true)
        private BigDecimal targetRate;

        @Schema(description = "目标完成率算不出来的原因，前端在 tooltip 里显示",
                example = "系统没有配置销售目标")
        private String targetNote;

        @Schema(description = "本月毛利率（%）；成本为 0 或没有签约方案时为 null —— 不编数",
                example = "32.5", nullable = true)
        private BigDecimal grossMarginRate;

        @Schema(description = "毛利率口径说明（按现价估算 / 无数据原因）")
        private String grossMarginNote;

        @Schema(description = "累计签约客户数：有过已签约方案（plan_main.status >= 3）的客户去重数，不是本月新增",
                example = "42")
        private Long signedCustomers;

        @Schema(description = "团队人员数", example = "8")
        private Long teamMembers;
    }

    // ==================== 待办 ====================

    @Schema(description = "工作台 - 待办漏斗")
    @Data
    public static class Pipeline {

        @Schema(description = "待跟进客户数（crm_customer.status = 2 意向客户）", example = "26")
        private Long followCustomers;

        @Schema(description = "待处理工单数（crm_aftersale.status ∈ 1 待派单 / 2 待接收 / 3 服务中）", example = "7")
        private Long pendingTickets;

        @Schema(description = "待出库单据数（销售单 status = 2 + 项目出货单 status = 2）", example = "4")
        private Long pendingStockOut;

        @Schema(description = "待采购到货数（pur_order.status = 3 已审核、尚未入库）", example = "3")
        private Long pendingPurchaseArrival;

        @Schema(description = "未签约项目数（prj_project.contract_id 为空且未作废）", example = "5")
        private Long unsignedProjects;
    }

    // ==================== 趋势 / 品类 / 项目 / 告警 ====================

    @Schema(description = "工作台 - 每日营收与回款")
    @Data
    public static class TrendPoint {

        @Schema(description = "日期 yyyy-MM-dd", example = "yyyy-MM-dd")
        private String date;

        @Schema(description = "当日营收（全部收入凭证）", example = "32000.00")
        private BigDecimal revenue;

        @Schema(description = "当日回款（收入凭证里 income_type = 回款 的部分）", example = "20000.00")
        private BigDecimal receipt;
    }

    @Schema(description = "工作台 - 品类销售占比")
    @Data
    public static class CategorySlice {

        @Schema(description = "品类名（产品没有品类时是「未分类」）", example = "智能照明")
        private String name;

        @Schema(description = "销售额", example = "128000.00")
        private BigDecimal amount;
    }

    @Schema(description = "工作台 - 在建项目行")
    @Data
    public static class ProjectRow {

        @Schema(description = "项目编号", example = "1024")
        private Long id;

        @Schema(description = "项目名称", example = "大锅小区 3-1801 全屋智能")
        private String name;

        @Schema(description = "客户名称；客户已删除时是 null", example = "张三")
        private String customerName;

        @Schema(description = "施工进度 0-100（prj_task 已完成任务数 / 总任务数）", example = "35")
        private Integer progress;

        @Schema(description = "项目金额（关联方案的折后总额；没有方案时是 0）", example = "128000.00")
        private BigDecimal amount;

        @Schema(description = "状态：1 待开工 2 施工中 3 已完成 4 已作废", example = "2")
        private Integer status;
    }

    /**
     * 告警
     *
     * type 是给前端做「跳到哪里」的判据，不在后端拼路由：
     * 路由属于前端路由表的内部约定，后端写死 '/aftersale/list' 之后，
     * 前端一改路径就全变成 404 死链。
     *   1 超时工单   → 售后工单列表
     *   2 库存低于安全值 → 库存
     *   3 签约超 30 天未回款 → 项目/合同
     */
    @Schema(description = "工作台 - 告警行")
    @Data
    public static class Alert {

        @Schema(description = "告警类型：1 超时工单 2 库存低于安全值 3 签约超 30 天未回款", example = "1")
        private Integer type;

        @Schema(description = "关联对象编号（工单号 / 产品编号 / 项目编号）", example = "1024")
        private Long targetId;

        @Schema(description = "标题，如「工单 AS202610280001 已超时 36 小时」", example = "工单 AS202610280001 已超时 36 小时")
        private String title;

        @Schema(description = "补充说明，如客户名 / 缺口数量 / 欠款金额", example = "客户：张三")
        private String content;

        @Schema(description = "严重度：1 提醒 2 警告 3 严重", example = "2")
        private Integer level;
    }

    // ==================== 当前项目 ====================

    @Schema(description = "工作台 - 当前项目主卡")
    @Data
    public static class CurrentProject {

        @Schema(description = "项目编号（19 位 ID 序列化为字符串）", example = "1024")
        private Long id;

        @Schema(description = "项目名称", example = "大锅小区 3-1801 全屋智能")
        private String name;

        @Schema(description = "项目业务编号，如 XM202610280001", example = "XM202610280001")
        private String projectNo;

        @Schema(description = "客户编号", example = "2048")
        private Long customerId;

        @Schema(description = "客户名称；客户已删除时为 null", example = "张三")
        private String customerName;

        @Schema(description = "项目经理编号", example = "100")
        private Long managerId;

        @Schema(description = "项目经理姓名；账号已删除时为 null", example = "李四")
        private String managerName;

        @Schema(description = "计划开工日 yyyy-MM-dd；未排期时为 null", example = "yyyy-MM-dd", nullable = true)
        private LocalDate startDate;

        @Schema(description = "计划完工日 yyyy-MM-dd；未排期时为 null", example = "yyyy-MM-dd", nullable = true)
        private LocalDate planEndDate;

        @Schema(description = "施工进度 0-100（已完成任务数 / 总任务数，向下取整）", example = "35")
        private Integer progress;

        @Schema(description = "状态：1 待开工 2 施工中 3 已完成 4 已作废", example = "2")
        private Integer status;

        @Schema(description = "施工任务总数", example = "40")
        private Long tasksTotal;

        @Schema(description = "已完成任务数（status >= 2）", example = "14")
        private Long tasksFinished;

        @Schema(description = "下一项待办；没有未完成任务时为 null", nullable = true)
        private NextTask nextTask;

        @Schema(description = "封面缩略图地址；当前无真实缩略资源时为 null，前端画线稿", nullable = true)
        private String coverUrl;
    }

    @Schema(description = "工作台 - 项目下一项待办")
    @Data
    public static class NextTask {

        @Schema(description = "任务编号", example = "3072")
        private Long id;

        @Schema(description = "阶段名", example = "管线敷设")
        private String stageName;

        @Schema(description = "阶段顺序 1-8", example = "3")
        private Integer stageSort;

        @Schema(description = "操作名", example = "完工")
        private String action;

        @Schema(description = "操作顺序 1-5", example = "4")
        private Integer actionSort;

        @Schema(description = "状态：0 待开始 1 进行中 2 已完成 3 已验收 4 已归档", example = "1")
        private Integer status;

        @Schema(description = "负责人编号", example = "100")
        private Long ownerId;

        @Schema(description = "实际开始时间；未开始时为 null", nullable = true)
        private LocalDateTime startTime;

        @Schema(description = "实际完成时间；未完成时为 null", nullable = true)
        private LocalDateTime endTime;
    }

}
