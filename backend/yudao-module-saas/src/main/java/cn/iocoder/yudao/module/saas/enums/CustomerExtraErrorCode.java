/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 客户管理增量板块错误码（号段 1_110_011_xxx）
 *
 * 号段确认：落笔前 grep 过全仓库（java / sql / ts / vue），
 * 1_110_001（客户导入导出）到 1_110_010 已被占用，1_110_011 全段为空。
 * 客户主 CRUD / 客户池用的是 1_100_001_xxx，客户自定义字段是 1_110_002_xxx，
 * 与本文件互不覆盖。
 *
 * 子段划分（并行开发时各改各的段，不会互相冲突）：
 *   0xx 搜索字段
 *   1xx 渠道
 *   2xx 门店预约
 *   3xx 客户设置字典
 *
 * 文案口径：说清「为什么不行 + 该怎么做」。
 * 「操作失败，请重试」这类提示在现场等于没说，店员只会重试到放弃。
 */
public interface CustomerExtraErrorCode {

    // ==================== 搜索字段 1_110_011_0xx ====================

    ErrorCode SEARCH_FIELD_NOT_EXISTS = new ErrorCode(1_110_011_000, "搜索字段不存在或已被删除");

    ErrorCode SEARCH_FIELD_KEY_DUPLICATE = new ErrorCode(1_110_011_001,
            "筛选条件【{}】已经配置过了，同一维度只能配一条");

    /**
     * 白名单外（比如手填了 house_area 这种没有对应列的值）
     *
     * 不兜底成「当文本处理」：渲染时找不到对应列，前端只能画一个输入框，
     * 用户填完点搜索没有任何效果 —— 比直接报错更难查。
     * 第二个参数把可用维度全部列出来，管理员照着改就行，不用去翻代码。
     */
    ErrorCode SEARCH_FIELD_KEY_UNSUPPORTED = new ErrorCode(1_110_011_002,
            "不支持的筛选维度【{}】，可用维度：{}");

    ErrorCode SEARCH_FIELD_OPTIONS_REQUIRED = new ErrorCode(1_110_011_004,
            "筛选条件【{}】是下拉类型，至少要配置 2 个选项（留空则使用系统内置选项）");

    ErrorCode SEARCH_FIELD_OPTIONS_DUPLICATE = new ErrorCode(1_110_011_005,
            "筛选条件【{}】的选项有重复：{}");

    // ==================== 渠道 1_110_011_1xx ====================

    ErrorCode CHANNEL_NOT_EXISTS = new ErrorCode(1_110_011_100, "渠道不存在或已被删除");

    ErrorCode CHANNEL_NAME_DUPLICATE = new ErrorCode(1_110_011_101,
            "渠道名称【{}】已存在，统计报表里两行同名会看不出区别");

    ErrorCode CHANNEL_CODE_DUPLICATE = new ErrorCode(1_110_011_102,
            "渠道编码【{}】已被占用，投放平台按编码回传线索，不能重复");

    /**
     * 渠道被客户引用时不允许删除
     *
     * 删掉渠道后 crm_customer.channel_id 会指向一个不存在的行，
     * 「渠道客户」页的统计会凭空少一批人，而且再也无法还原是哪来的。
     * 引导用户改成「停用」—— 停用后不再出现在新建客户的下拉里，历史统计不受影响。
     */
    ErrorCode CHANNEL_IN_USE = new ErrorCode(1_110_011_103,
            "渠道【{}】下还有 {} 个客户，不能删除。请改用「停用」，历史统计不受影响");

    // ==================== 门店预约 1_110_011_2xx ====================

    ErrorCode APPOINTMENT_NOT_EXISTS = new ErrorCode(1_110_011_200, "预约不存在或已被删除");

    /**
     * 时段冲突
     *
     * 四个占位符：新预约时间 / 冲突窗口分钟数 / 已有预约时间 / 已有预约客户名。
     * 只说「该时段已被预约」的话，前台不知道被谁占了、差几分钟，
     * 会反复改一个相近的时间继续撞。
     */
    ErrorCode APPOINTMENT_TIME_CONFLICT = new ErrorCode(1_110_011_201,
            "{} 前后 {} 分钟内该门店已有预约（{} {}），请换一个时段");

    ErrorCode APPOINTMENT_STATUS_INVALID = new ErrorCode(1_110_011_202,
            "预约状态【{}】不是合法状态，仅支持 1 待确认 / 2 已确认 / 3 已到店 / 4 已取消 / 5 爽约");

    /**
     * 状态流转被拒：{}1 = 当前状态文案，{}2 = 想做的动作
     * 与采购单 / 盘点单同一口径：说清「现在是什么状态」，别只说「操作被拒绝」。
     */
    ErrorCode APPOINTMENT_STATUS_FORBIDDEN = new ErrorCode(1_110_011_203,
            "预约当前状态为「{}」，不能{}");

    /**
     * 条件更新抢位失败：说明这条预约刚被别的账号改过
     * 必须让用户刷新，而不是静默覆盖 —— 前台两个人同时点「已到店/已取消」时，
     * 后点的那个会把前者刚写的结果盖掉，且没有人知道自己被覆盖了。
     */
    ErrorCode APPOINTMENT_STATUS_CHANGED = new ErrorCode(1_110_011_204,
            "预约状态已被其他人变更（当前：{}），请刷新后重试");

    ErrorCode APPOINTMENT_TIME_REQUIRED = new ErrorCode(1_110_011_205,
            "预约时间不能为空，也不能早于今天 00:00");

    ErrorCode APPOINTMENT_CUSTOMER_NAME_REQUIRED = new ErrorCode(1_110_011_206,
            "客户姓名不能为空，散客到店也要留一个称呼");

    ErrorCode APPOINTMENT_UPDATE_FORBIDDEN = new ErrorCode(1_110_011_207,
            "只有「待确认 / 已确认」的预约可以修改，当前状态：{}。已到店/已取消/爽约请先改回待确认");

    ErrorCode APPOINTMENT_PHONE_INVALID = new ErrorCode(1_110_011_208,
            "手机号格式不正确，请填 11 位大陆手机号");

    /** 跨门店操作预约：查询侧已按门店收束，写入侧不拦就是「知道 id 就能改别人门店的排期」 */
    ErrorCode APPOINTMENT_NO_PERMISSION = new ErrorCode(1_110_011_209,
            "无权操作其他门店的预约");

    // ==================== 客户设置字典 1_110_011_3xx ====================

    ErrorCode SETTING_DICT_KEY_INVALID = new ErrorCode(1_110_011_300,
            "不支持的字典分类【{}】，只能是客户等级/意向程度/客户来源/跟进状态/房屋类型/装修阶段");

    ErrorCode SETTING_NOT_EXISTS = new ErrorCode(1_110_011_301, "字典选项不存在或已被删除");

    ErrorCode SETTING_LABEL_DUPLICATE = new ErrorCode(1_110_011_302,
            "分类【{}】下已经有「{}」这个选项了");

    ErrorCode SETTING_LABEL_REQUIRED = new ErrorCode(1_110_011_303, "选项名称不能为空");
}
