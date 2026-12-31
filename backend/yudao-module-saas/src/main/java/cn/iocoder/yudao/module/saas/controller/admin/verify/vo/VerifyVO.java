/*
 * Copyright (c) 2026 安徽肆米智能科技有限公司
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package cn.iocoder.yudao.module.saas.controller.admin.verify.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 核销码相关 VO
 *
 * <p>放在一个文件里用静态内部类：这几个都只有 3~6 个字段，拆成 4 个文件只会让目录难扫。
 */
public class VerifyVO {

    @Schema(description = "生成核销码")
    @Data
    public static class GenerateReq {
        @NotEmpty(message = "批次名称不能为空")
        private String name;
        /** 1 表单报名 2 培训签到 3 活动入场 4 优惠券 9 其它 */
        private Integer bizType;
        /** 关联业务对象：报名表 key / 课次 id / 活动 id */
        private String bizRef;
        @NotNull(message = "生成数量不能为空")
        @Min(value = 1, message = "至少生成 1 个")
        @Max(value = 10000, message = "单次最多 10000 个")
        private Integer count;
        private String remark;
    }

    @Schema(description = "核销请求（扫码端）")
    @Data
    public static class ConsumeReq {
        @NotNull(message = "租户不能为空")
        private Long tenantId;
        @NotEmpty(message = "核销码不能为空")
        private String code;
        /** 核销人：员工账号、openid 或工号，留痕用 */
        private String usedBy;
        private String remark;
    }

    @Schema(description = "核销结果")
    @Data
    public static class ConsumeResp {
        private String code;
        private String batchName;
        private Integer bizType;
        private java.time.LocalDateTime usedTime;
        /** 这张码是第几个核销的（让现场知道进度） */
        private Integer usedCount;
        private Integer totalCount;
    }
}
