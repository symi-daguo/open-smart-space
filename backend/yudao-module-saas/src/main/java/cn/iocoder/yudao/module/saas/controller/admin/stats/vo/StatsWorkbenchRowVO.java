package cn.iocoder.yudao.module.saas.controller.admin.stats.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 工作台 - 聚合查询的「中间行」
 *
 * 这些类只被 WorkbenchMapper 的原生 SQL 结果集映射，**不会**直接返回给前端
 * （Service 会把它们拼成 {@link StatsWorkbenchRespVO.Alert}）。
 * 单独一个文件而不是塞进 RespVO：RespVO 是对外契约，中间行的字段增删不该动契约。
 */
@Schema(description = "工作台 - 聚合中间行")
public class StatsWorkbenchRowVO {

    /** 在建项目行（带回任务计数，进度由 Service 换算） */
    @Data
    public static class ProjectTop {

        private Long id;
        private String name;
        /** 1 待开工 2 施工中 3 已完成 4 已作废 */
        private Integer status;
        /** 客户名；客户已删除时为 null */
        private String customerName;
        /** 方案折后总额；没有方案时为 0 */
        private BigDecimal amount;
        /** 施工任务总数 */
        private Long taskTotal;
        /** 已完成任务数（status >= 2） */
        private Long taskDone;
    }

    /** 超时工单行 */
    @Data
    public static class OverdueTicket {

        private Long id;
        private String ticketNo;
        /** 客户名；客户已删除时为 null */
        private String customerName;
        private LocalDateTime createTime;
    }

    /** 库存低于安全值的产品行 */
    @Data
    public static class LowStock {

        private Long productId;
        private String productName;
        /** 各仓在库合计 */
        private Long quantity;
        /** 各仓安全库存阈值合计 */
        private Long alarmQty;
    }

    /** 签约超 30 天未回款的项目行 */
    @Data
    public static class UnpaidProject {

        private Long projectId;
        private String projectName;
        private LocalDateTime signTime;
        /** 签约金额（方案折后总额） */
        private BigDecimal signedAmount;
        /** 已回款（该项目下全部收入凭证合计） */
        private BigDecimal receivedAmount;
    }
}
