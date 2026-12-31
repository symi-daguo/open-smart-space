/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * 方案设计器错误码（号段 1_110_010_xxx）
 *
 * 号段来源：写入前 grep 过全仓库（java + sql + ts + vue），1_110_010 为空。
 * 已占用的相邻段位：1_110_001（客户导入）、1_110_002（客户字段）、1_110_003（库存盘点）、
 * 1_110_004（项目三单）、1_110_007（库存单据）、1_110_008（采购）、1_110_009（组织架构）。
 *
 * 单独成接口，不塞进 {@link ErrorCodeConstants}：那个文件是并行开发时所有人都会改的
 * 公共文件，往里加行必然冲突；设计器的错误码也只有本模块用得上。
 *
 * 方案不存在 / 无权操作其他门店的方案 这两个**复用** {@link ErrorCodeConstants} 里的
 * PLAN_NOT_EXISTS / PLAN_NO_PERMISSION —— 同一个语义造两个码，前端按 code 分支时会漏。
 */
public interface PlanDesignerErrorCode {

    // ==================== 户型图 1_110_010_0xx ====================

    ErrorCode FLOORPLAN_NOT_EXISTS = new ErrorCode(1_110_010_000, "户型图不存在，可能已被其他人删除，请刷新");

    /**
     * {}1 = 房间数
     * 必须把数字报出来：只说「不能删」，用户不知道该先处理哪几个房间。
     */
    ErrorCode FLOORPLAN_HAS_ROOMS = new ErrorCode(1_110_010_001,
            "这张户型图上还有 {} 个房间，不能删除。请先把房间移到其他户型图，或先删除房间");

    ErrorCode FLOORPLAN_IMAGE_REQUIRED = new ErrorCode(1_110_010_002,
            "户型图必须上传底图，没有底图的图层放着也看不见");

    // ==================== 房间轮廓 1_110_010_1xx ====================

    ErrorCode ROOM_NOT_EXISTS = new ErrorCode(1_110_010_100, "房间不存在，可能已被其他人删除，请刷新");

    ErrorCode ROOM_SHAPE_INVALID = new ErrorCode(1_110_010_101,
            "房间轮廓不完整：矩形需要 x/y/宽/高 且宽高大于 0，多边形至少需要 3 个顶点");

    ErrorCode ROOM_POLYGON_INVALID = new ErrorCode(1_110_010_102,
            "房间轮廓的多边形顶点不是合法的坐标数组，请重新绘制");

    /** {}1 = 房间名，{}2 = 点位数 */
    ErrorCode ROOM_HAS_ITEMS = new ErrorCode(1_110_010_103,
            "房间「{}」里还有 {} 个点位，不能删除。请先把点位移到其他房间或删除点位");

    // ==================== 点位 1_110_010_2xx ====================

    // 抛出点会带上具体点位号。消息里必须有 {}，否则 ServiceExceptionUtil.doFormat 会判
    // 「参数过多」，把真实点位吞掉只留一句通用文案，还额外打一条 ERROR 日志。
    ErrorCode ITEM_NOT_EXISTS = new ErrorCode(1_110_010_200, "点位不存在（{}），可能已被其他人删除，请刷新");

    /**
     * plan_item 没有 floorplan_id 列，点位归哪张图是「房间 → 户型图」反查出来的。
     * 所以新建点位必须带房间，否则落不到任何一张图上（只能进「未归属户型图」）。
     */
    ErrorCode ITEM_ROOM_REQUIRED = new ErrorCode(1_110_010_201,
            "新建点位必须选择房间：点位是按房间挂到户型图上的，没有房间就无法在图上定位");

    ErrorCode ITEM_PRODUCT_NOT_EXISTS = new ErrorCode(1_110_010_202,
            "点位对应的产品不存在或已停用：{}");

    /** {}1 = 产品名，{}2 = 方案折扣后单价，{}3 = 最低零售价 */
    ErrorCode ITEM_PRICE_BELOW_MIN_RETAIL = new ErrorCode(1_110_010_203,
            "产品「{}」按方案折扣算出的单价 {} 低于最低零售价 {}，不能在设计器里直接放置。请调整方案折扣");

    /** {}1 = 横坐标，{}2 = 纵坐标 */
    ErrorCode ITEM_POSITION_INVALID = new ErrorCode(1_110_010_204,
            "点位坐标不合法（{}, {}）：坐标必须是非负的原图像素值");

    /**
     * 绑定时设备不存在。
     *
     * 不复用 IotErrorCode 的 DEVICE_NOT_EXISTS：那句文案是给「设备管理」页面用的，
     * 这里要提示的是「你要绑的这台设备已经不在了，请重新选」，场景不同。
     */
    // ==================== 户型图风格 1_110_010_4xx ====================

    ErrorCode STYLE_NOT_SUPPORTED = new ErrorCode(1_110_010_400, "不支持的风格「{}」");
    ErrorCode STYLE_RENDER_FAILED = new ErrorCode(1_110_010_401, "「{}」风格渲染失败，请换一张户型图重试");
    ErrorCode STYLE_SOURCE_UNREADABLE = new ErrorCode(1_110_010_402,
            "读不到原图，无法生成风格；请确认原图仍在（未被删除或存储失效）");
    ErrorCode VARIANT_NOT_EXISTS = new ErrorCode(1_110_010_403, "这个风格变体不存在或不属于当前户型图");

    // ==================== 墙体 / 门窗 1_110_010_3xx ====================

    ErrorCode WALL_NOT_EXISTS = new ErrorCode(1_110_010_300, "墙段不存在，可能已被删除，请刷新");
    ErrorCode WALL_ZERO_LENGTH = new ErrorCode(1_110_010_301,
            "墙的起点和终点重合了，这样的墙无法参与光照与信号计算");
    ErrorCode OPENING_NOT_EXISTS = new ErrorCode(1_110_010_302, "门窗不存在，可能已被删除，请刷新");
    ErrorCode OPENING_WALL_MISMATCH = new ErrorCode(1_110_010_303, "这个门窗不属于当前方案的墙");

    ErrorCode DEVICE_NOT_EXISTS = new ErrorCode(1_110_010_206, "要绑定的设备不存在，可能已被删除，请重新选择");

    ErrorCode ITEM_NOT_IN_PLAN = new ErrorCode(1_110_010_205,
            "批量保存里有点位不属于该方案（{}），已拒绝整批保存。请刷新后重试");

    // ==================== 客户分享 1_110_010_5xx ====================

    ErrorCode SHARE_NOT_EXISTS = new ErrorCode(1_110_010_500,
            "这个分享链接不存在，可能已被删除。请联系设计师重新发一份");
    ErrorCode SHARE_REVOKED = new ErrorCode(1_110_010_501,
            "这个分享链接已被撤销。请联系设计师重新发一份");
    ErrorCode SHARE_EXPIRED = new ErrorCode(1_110_010_502,
            "这个分享链接已过期。请联系设计师重新发一份");
    ErrorCode SHARE_TOKEN_EMPTY = new ErrorCode(1_110_010_503,
            "链接不完整，缺少分享标识。请确认完整复制了整条链接");
    ErrorCode SHARE_ALREADY_REVOKED = new ErrorCode(1_110_010_504, "这条分享已经是撤销状态了");

    /*
     * 限流用三个不同的码 + 三句不同的话。
     *
     * 客户看不懂 429，但看得懂「刷新太频繁」「今天次数用完了」——
     * 而且三种情况的处置方式不同（等一会儿 / 找顾问 / 明天再来），
     * 合并成一句「请求过多」等于让人干瞪眼。
     */
    ErrorCode SHARE_DEVICE_DISABLED = new ErrorCode(1_110_010_508,
            "这条分享没有开放设备操作，请联系您的顾问");
    ErrorCode SHARE_RATE_LIMITED_MINUTE = new ErrorCode(1_110_010_505,
            "打开太频繁了，请稍等一会儿再试");
    ErrorCode SHARE_RATE_LIMITED_IP_DAY = new ErrorCode(1_110_010_506,
            "这份方案今天的访问次数已用完，请联系您的顾问");
    ErrorCode SHARE_RATE_LIMITED_TOKEN_DAY = new ErrorCode(1_110_010_507,
            "这个链接今天的访问量已达上限，请明天再看或联系您的顾问");

    /*
     * 1.0.10 分享页回执：错误话术同样是给客户看的（免登录接口），
     * 能告诉他「怎么改」就不要只说「参数错误」。
     */
    ErrorCode SHARE_RECEIPT_TYPE_INVALID = new ErrorCode(1_110_010_509,
            "请选择回执类型（确认方案 / 有疑问 / 想调整方案 / 预约沟通）");
    ErrorCode SHARE_RECEIPT_CONTENT_TOO_LONG = new ErrorCode(1_110_010_510,
            "留言最多 500 字，请精简后再提交");
    ErrorCode SHARE_RECEIPT_CONTACT_INVALID = new ErrorCode(1_110_010_511,
            "联系电话格式不对，请填 5–30 位数字（可带 + - 空格）");
    ErrorCode SHARE_RECEIPT_RATE_LIMITED = new ErrorCode(1_110_010_512,
            "提交太频繁了，请稍等一会儿再试");
    ErrorCode SHARE_RECEIPT_NOT_EXISTS = new ErrorCode(1_110_010_513,
            "这条回执不存在，可能已被删除，请刷新后重试");

    // ==================== 外部设计器 JSON 导入 1_110_010_6xx ====================

    /** {}1 = 解析失败原因 */
    ErrorCode DESIGNER_JSON_INVALID = new ErrorCode(1_110_010_600, "设计器 JSON 解析失败：{}");

    /**
     * JSON 结构合法但里面没有任何可落库的坐标。
     *
     * 不复用 DESIGNER_JSON_INVALID：那条会说"解析失败"，而这里是被解析成功的空方案，
     * 让用户去查语法是浪费时间，要说清楚是"导错了文件"。
     */
    ErrorCode DESIGNER_JSON_EMPTY = new ErrorCode(1_110_010_601,
            "JSON 里没有可导入的墙或房间，请确认导出的是户型设计器的方案文件");

    // ==================== 整层事务快照保存 1_110_010_7xx ====================

    /** {}1 = 当前最新版本号 */
    ErrorCode SNAPSHOT_REVISION_CONFLICT = new ErrorCode(409,
            "数据已被其他页面更新（当前版本 {}），请刷新后重试");

    ErrorCode SNAPSHOT_REVISION_REQUIRED = new ErrorCode(1_110_010_701,
            "缺少版本号，无法保存（请刷新页面后重试）");

    ErrorCode SNAPSHOT_TOO_LARGE = new ErrorCode(1_110_010_702,
            "一次保存的数据量过大，请刷新页面后重试");

    ErrorCode REPORT_INVALID = new ErrorCode(1_110_010_703, "分析报告参数不完整");

    ErrorCode REPORT_TOO_LARGE = new ErrorCode(1_110_010_704, "分析报告数据过大");

    // ==================== 分享活动时间线 1_110_010_51x ====================

    ErrorCode SHARE_ACTIVITY_TYPE_INVALID = new ErrorCode(1_110_010_514,
            "只支持翻页 / 停留两类活动上报");
}
