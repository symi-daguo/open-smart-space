/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.stats.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 工作台日历
 *
 * 为什么按「天」分组而不是让前端自己算：
 *   一个月的原始事件可能有几百条，前端分组要写一遍日期逻辑（跨月、时区、空天）。
 *   后端一条聚合 SQL 出来就是分组结果，前端只管画格子。
 */
@Schema(description = "管理后台 - 工作台日历 Response VO")
@Data
public class WorkbenchCalendarRespVO {

    @Schema(description = "年", example = "2026")
    private Integer year;

    @Schema(description = "月（1-12）", example = "10")
    private Integer month;

    @Schema(description = "今天（yyyy-MM-dd），前端用来高亮", example = "yyyy-MM-dd")
    private String today;

    @Schema(description = "有事件的天；没有事件的天不返回，前端自己补空格")
    private List<DayVO> days = new ArrayList<>();

    @Schema(description = "本月事件总数")
    private Integer total;

    @Schema(description = "某一天的事件")
    @Data
    public static class DayVO {

        @Schema(description = "日期 yyyy-MM-dd", example = "yyyy-MM-dd")
        private String date;

        @Schema(description = "当天事件数")
        private Integer count;

        private List<ItemVO> items = new ArrayList<>();
    }

    @Schema(description = "单条事件")
    @Data
    public static class ItemVO {

        /**
         * 事件类型：project_start / project_end / task_start / task_end /
         * dispatch_start / dispatch_end / appointment / follow
         *
         * 只给英文 key，中文文案与前缀图标由前端映射 —— 后端不该管「用什么图标」。
         */
        @Schema(description = "事件类型", example = "task_start")
        private String kind;

        @Schema(description = "标题", example = "大锅小区样板间 · 布线 · 开槽")
        private String title;

        @Schema(description = "业务状态原值")
        private String status;

        @Schema(description = "时间 HH:mm，只有时刻有意义时才有值")
        private String time;

        @Schema(description = "关联业务 id，点了能跳过去")
        private String bizId;
    }
}
